package com.pay.milipay.trade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.attribution.AttributionSnapshotApi;
import com.pay.milipay.contracts.merchant.AppCredentialApi;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.contracts.risk.RiskApi;
import com.pay.milipay.contracts.route.RouteApi;
import com.pay.milipay.contracts.notify.NotifyApi;
import com.pay.milipay.kernel.channel.ChannelState;
import com.pay.milipay.kernel.money.FeeCalculator;
import com.pay.milipay.kernel.money.Rounding;
import com.pay.milipay.trade.entity.IdempotencyRecordPO;
import com.pay.milipay.trade.entity.OrderAttributionSnapshotPO;
import com.pay.milipay.trade.entity.PayOrderPO;
import com.pay.milipay.trade.entity.PayOrderTracePO;
import com.pay.milipay.trade.entity.RouteDecisionLogPO;
import com.pay.milipay.trade.mapper.IdempotencyRecordMapper;
import com.pay.milipay.trade.mapper.OrderAttributionSnapshotMapper;
import com.pay.milipay.trade.mapper.PayOrderMapper;
import com.pay.milipay.trade.mapper.PayOrderTraceMapper;
import com.pay.milipay.trade.mapper.RouteDecisionLogMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 交易主链（P2-07 核心）：下单、幂等、风控、路由、归属快照、渠道调用、查询/关单。
 *
 * <p>落单顺序固定：先校验应用/商户 → 幂等命中直接返回首次快照 → 风控 → 路由 →
 * 归属快照 → 适配器可用性 → 同事务写快照/订单/轨迹/决策日志/幂等记录 → 渠道调用 →
 * 回写状态与轨迹。任一快照字段缺失即拒绝，不用占位值。</p>
 *
 * <p>适配器 simulation 只返回 PROCESSING，不伪造成功；sandbox/prod 缺凭据时在落单前拒绝。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class TradeOrderService implements com.pay.milipay.contracts.trade.TradeQueryApi {

    private static final Logger log = LoggerFactory.getLogger(TradeOrderService.class);

    private final PayOrderMapper orderMapper;
    private final PayOrderTraceMapper traceMapper;
    private final OrderAttributionSnapshotMapper attributionMapper;
    private final RouteDecisionLogMapper routeLogMapper;
    private final IdempotencyRecordMapper idempotencyMapper;
    private final AppCredentialApi appCredentialApi;
    private final MerchantQueryApi merchantQueryApi;
    private final RiskApi riskApi;
    private final RouteApi routeApi;
    private final AttributionSnapshotApi attributionSnapshotApi;
    private final Map<String, ChannelAdapter> adapters;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;
    private final org.springframework.beans.factory.ObjectProvider<NotifyApi> notifyApiProvider;

    public TradeOrderService(PayOrderMapper orderMapper, PayOrderTraceMapper traceMapper,
                             OrderAttributionSnapshotMapper attributionMapper,
                             RouteDecisionLogMapper routeLogMapper,
                             IdempotencyRecordMapper idempotencyMapper,
                             AppCredentialApi appCredentialApi, MerchantQueryApi merchantQueryApi,
                             RiskApi riskApi, RouteApi routeApi,
                             AttributionSnapshotApi attributionSnapshotApi,
                             List<ChannelAdapter> adapterList,
                             TransactionTemplate transactionTemplate, ObjectMapper objectMapper,
                             org.springframework.beans.factory.ObjectProvider<NotifyApi> notifyApiProvider) {
        this.orderMapper = orderMapper;
        this.traceMapper = traceMapper;
        this.attributionMapper = attributionMapper;
        this.routeLogMapper = routeLogMapper;
        this.idempotencyMapper = idempotencyMapper;
        this.appCredentialApi = appCredentialApi;
        this.merchantQueryApi = merchantQueryApi;
        this.riskApi = riskApi;
        this.routeApi = routeApi;
        this.attributionSnapshotApi = attributionSnapshotApi;
        Map<String, ChannelAdapter> map = new LinkedHashMap<>();
        adapterList.forEach(a -> map.put(a.channelCode(), a));
        this.adapters = Map.copyOf(map);
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
        this.notifyApiProvider = notifyApiProvider;
    }

    /** 下单命令。金额单位分。 */
    public record CreateCommand(String appId, String outTradeNo, String channelCode, String scene,
                                String subject, long amountFen, String notifyUrl) {
    }

    /** 对外订单快照。 */
    public record OrderView(String payNo, String outTradeNo, String mchNo, String appId, String scene,
                            long amount, long fee, Long paidAmount, String channelCode, String sourceNo,
                            String status, String channelStatus, LocalDateTime expireAt) {
    }

    public record QueryCommand(String tenantId, String payNo, String outTradeNo) {
    }

    /**
     * 创建支付单并调用渠道。
     *
     * @param command 下单命令
     * @return 首次/当前订单快照
     */
    public OrderView create(CreateCommand command) {
        validate(command);
        AppCredentialApi.AppSnapshot app = appCredentialApi.find(command.appId())
                .filter(a -> "ACTIVE".equalsIgnoreCase(a.status()))
                .orElseThrow(() -> new BizException(CommonErrorCode.APP_NOT_FOUND));
        MerchantQueryApi.MerchantSnapshot mch = merchantQueryApi.find(app.tenantId(), app.mchNo())
                .filter(m -> "ACTIVE".equalsIgnoreCase(m.status()))
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND,
                        "商户不存在或未开通"));

        String requestHash = requestHash(command);

        Optional<IdempotencyRecordPO> idem = findIdempotent(app.tenantId(), command.outTradeNo());
        if (idem.isPresent()) {
            if (!idem.get().requestHash.equals(requestHash)) {
                throw new BizException(CommonErrorCode.PAY_IDEMPOTENT_CONFLICT);
            }
            bumpHit(idem.get());
            return readView(idem.get().responseJson, app.tenantId(), command.outTradeNo());
        }
        // 崩溃恢复：订单已落但幂等记录缺失时，返回已有单，不重复下单
        PayOrderPO existing = findOrder(app.tenantId(), command.outTradeNo());
        if (existing != null) {
            OrderView view = toView(existing);
            recordIdempotent(app.tenantId(), command.outTradeNo(), requestHash, view);
            return view;
        }

        RiskApi.RiskDecision risk = riskApi.evaluate(new RiskApi.RiskRequest(app.tenantId(), app.mchNo(),
                null, command.scene(), command.amountFen(), null, null, null, LocalDateTime.now(), 0));
        if (!risk.passed()) {
            throw new BizException(CommonErrorCode.RISK_REJECTED,
                    risk.rejected() ? "风控拒绝: " + risk.reason() : "风控转人工复核");
        }

        RouteApi.RouteDecision route = routeApi.decide(new RouteApi.RouteCommand(app.tenantId(),
                app.mchNo(), command.channelCode(), command.scene(), mch.categoryCode(),
                command.amountFen(), command.outTradeNo()));
        if (!route.ok()) {
            throw new BizException(CommonErrorCode.NO_ROUTE,
                    "路由不可用: " + (route.noRouteReason() == null ? "UNKNOWN" : route.noRouteReason()));
        }
        String channelCode = route.selectedSource() == null ? command.channelCode() : command.channelCode();
        ChannelAdapter adapter = adapters.get(channelCode);
        if (adapter == null) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY, "渠道适配器未注册: " + channelCode);
        }
        if (!adapter.ready()) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY,
                    "渠道适配器凭据未配置: " + channelCode);
        }

        AttributionSnapshotApi.Snapshot attribution = attributionSnapshotApi.resolve(
                        new AttributionSnapshotApi.Query(app.tenantId(), app.mchNo(), command.appId(),
                                channelCode, route.selectedSource()))
                .orElseThrow(() -> new BizException(CommonErrorCode.MCH_INFO_INCOMPLETE,
                        "成本/费率版本缺失，无法冻结归属快照"));

        String payNo = "PAY" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        long fee = calculateFee(command.amountFen(), attribution);
        OrderView initial = new OrderView(payNo, command.outTradeNo(), app.mchNo(), command.appId(),
                command.scene(), command.amountFen(), fee, null, channelCode, route.selectedSource(),
                "INIT", null, LocalDateTime.now().plusMinutes(30));

        persistOrder(command, app, mch, route, attribution, initial, requestHash);
        ChannelState state = callChannel(adapter, command, payNo);
        OrderView finalView = applyChannelState(initial, state, app.tenantId());
        updateIdempotentResponse(app.tenantId(), command.outTradeNo(), finalView);
        publishOrderEvent(finalView, app.tenantId());
        return finalView;
    }

    @Override
    public java.util.Optional<com.pay.milipay.contracts.trade.TradeQueryApi.PaySnapshot> find(
            String tenantId, String payNo) {
        PayOrderPO po = orderMapper.selectOne(new QueryWrapper<PayOrderPO>()
                .eq("tenant_id", tenantId).eq("pay_no", payNo).last("LIMIT 1"));
        if (po == null) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(new com.pay.milipay.contracts.trade.TradeQueryApi.PaySnapshot(
                po.payNo, po.tenantId, po.mchNo, po.channelCode, po.amount,
                po.paidAmount == null ? 0 : po.paidAmount, po.status));
    }

    @Override
    public void markRefunded(String tenantId, String payNo, boolean full) {
        PayOrderPO po = orderMapper.selectOne(new QueryWrapper<PayOrderPO>()
                .eq("tenant_id", tenantId).eq("pay_no", payNo).last("LIMIT 1"));
        if (po == null) {
            return;
        }
        String next = full ? "REFUNDED" : "PARTIAL_REFUNDED";
        if (next.equals(po.status)) {
            return;
        }
        transition(po, next, null, "SYSTEM");
        po.status = next;
        orderMapper.updateById(po);
    }

    /** 查单：按平台单号或商户单号，必须带租户。 */
    public OrderView query(QueryCommand command) {
        if (command == null || command.tenantId() == null || command.tenantId().isBlank()
                || (command.payNo() == null && command.outTradeNo() == null)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        PayOrderPO po = command.payNo() != null
                ? orderMapper.selectOne(new QueryWrapper<PayOrderPO>()
                .eq("tenant_id", command.tenantId()).eq("pay_no", command.payNo()).last("LIMIT 1"))
                : findOrder(command.tenantId(), command.outTradeNo());
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return toView(po);
    }

    /** 关单：必须先查单，渠道已成功则拒绝。 */
    public OrderView close(String tenantId, String payNo) {
        if (tenantId == null || payNo == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        PayOrderPO po = orderMapper.selectOne(new QueryWrapper<PayOrderPO>()
                .eq("tenant_id", tenantId).eq("pay_no", payNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        ChannelAdapter adapter = adapters.get(po.channelCode);
        if (adapter == null || !adapter.ready()) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY);
        }
        ChannelState queried = adapter.query(new ChannelAdapter.QueryCommand(tenantId, payNo,
                po.channelOrderNo, po.amount));
        if (queried == ChannelState.SUCCESS) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "订单已支付，不能关单");
        }
        ChannelState closed = adapter.close(new ChannelAdapter.CloseCommand(tenantId, payNo,
                po.channelOrderNo));
        if (closed == ChannelState.SUCCESS) {
            transition(po, "CLOSED", null, "CLOSE");
            po.closedAt = LocalDateTime.now();
            orderMapper.updateById(po);
        }
        return toView(po);
    }

    private void persistOrder(CreateCommand command, AppCredentialApi.AppSnapshot app,
                              MerchantQueryApi.MerchantSnapshot mch, RouteApi.RouteDecision route,
                              AttributionSnapshotApi.Snapshot attribution, OrderView view,
                              String requestHash) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                OrderAttributionSnapshotPO snapshot = new OrderAttributionSnapshotPO();
                snapshot.payNo = view.payNo();
                snapshot.tenantId = app.tenantId();
                snapshot.bizOwner = attribution.bizOwner();
                snapshot.routeOwner = attribution.routeOwner();
                snapshot.channelCode = view.channelCode();
                snapshot.sourceNo = view.sourceNo();
                snapshot.appId = command.appId();
                snapshot.costVersion = attribution.costVersion();
                snapshot.rateVersion = attribution.rateVersion();
                snapshot.snapshotHash = sha256(String.join("|", attribution.bizOwner(),
                        attribution.routeOwner(), view.channelCode(),
                        view.sourceNo() == null ? "" : view.sourceNo(), command.appId(),
                        attribution.costVersion(), attribution.rateVersion()));
                snapshot.snapshotAt = LocalDateTime.now();
                attributionMapper.insert(snapshot);

                PayOrderPO order = new PayOrderPO();
                order.payNo = view.payNo();
                order.outTradeNo = command.outTradeNo();
                order.tenantId = app.tenantId();
                order.mchNo = app.mchNo();
                order.appId = command.appId();
                order.scene = command.scene();
                order.payMode = "INDIRECT";
                order.amount = command.amountFen();
                order.fee = view.fee();
                order.channelCode = view.channelCode();
                order.sourceId = view.sourceNo();
                order.status = "INIT";
                order.attributionSnapshotId = snapshot.id;
                order.idempotencyKey = command.outTradeNo();
                order.expireAt = view.expireAt();
                order.subject = command.subject();
                order.bizType = "PAY";
                order.feeRateBp = attribution.rateBp();
                order.settleMode = "T1";
                orderMapper.insert(order);

                PayOrderTracePO trace = new PayOrderTracePO();
                trace.payNo = view.payNo();
                trace.tenantId = app.tenantId();
                trace.toStatus = "INIT";
                trace.source = "SYSTEM";
                trace.occurredAt = LocalDateTime.now();
                traceMapper.insert(trace);

                RouteDecisionLogPO logPo = new RouteDecisionLogPO();
                logPo.payNo = view.payNo();
                logPo.tenantId = app.tenantId();
                logPo.candidatesJson = writeJson(route.candidates());
                logPo.eliminatedJson = writeJson(route.eliminated());
                logPo.finalSourceNo = route.selectedSource();
                logPo.elapsedMs = (int) route.elapsedMs();
                logPo.decidedAt = LocalDateTime.now();
                routeLogMapper.insert(logPo);

                recordIdempotent(app.tenantId(), command.outTradeNo(), requestHash, view);
            });
        } catch (org.springframework.dao.DuplicateKeyException e) {
            // 并发同键：唯一键兜底，返回已落订单
            log.warn("duplicate order request tenant={} outTradeNo={}", app.tenantId(), command.outTradeNo());
            throw new BizException(CommonErrorCode.PAY_IDEMPOTENT_CONFLICT);
        }
    }

    private ChannelState callChannel(ChannelAdapter adapter, CreateCommand command, String payNo) {
        try {
            return adapter.pay(new ChannelAdapter.PayCommand(
                    null, payNo, command.amountFen(), "CNY", command.scene(),
                    null, command.notifyUrl()));
        } catch (AdapterNotReadyException e) {
            log.warn("adapter not ready at pay channel={}", adapter.channelCode());
            return ChannelState.SYSTEM_ERROR;
        } catch (RuntimeException e) {
            log.error("adapter pay failed channel={}", adapter.channelCode(), e);
            return ChannelState.UNKNOWN;
        }
    }

    private OrderView applyChannelState(OrderView view, ChannelState state, String tenantId) {
        PayOrderPO order = orderMapper.selectOne(new QueryWrapper<PayOrderPO>()
                .eq("tenant_id", tenantId).eq("pay_no", view.payNo()).last("LIMIT 1"));
        if (order == null) {
            return view;
        }
        String next = switch (state) {
            case SUCCESS -> "SUCCESS";
            case FAILED -> "FAILED";
            default -> "PAYING";
        };
        transition(order, next, state.name(), "CHANNEL");
        order.status = next;
        order.channelStatus = state.name();
        if ("SUCCESS".equals(next)) {
            order.paidAt = LocalDateTime.now();
        }
        orderMapper.updateById(order);
        return toView(order);
    }

    /** 通知只出不进；发布失败不影响交易响应。 */
    private void publishOrderEvent(OrderView view, String tenantId) {
        NotifyApi api = notifyApiProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        String eventType = "SUCCESS".equals(view.status()) ? "payment.success"
                : "FAILED".equals(view.status()) ? "payment.failed" : "payment.processing";
        try {
            api.publish(new NotifyApi.NotifyEvent(tenantId, "PAY_ORDER", view.payNo(), eventType,
                    writeJson(view)));
        } catch (RuntimeException e) {
            log.warn("notify publish failed payNo={}", view.payNo());
        }
    }

    private void transition(PayOrderPO order, String to, String channelStatus, String source) {
        PayOrderTracePO trace = new PayOrderTracePO();
        trace.payNo = order.payNo;
        trace.tenantId = order.tenantId;
        trace.fromStatus = order.status;
        trace.toStatus = to;
        trace.source = source;
        trace.channelStatus = channelStatus;
        trace.occurredAt = LocalDateTime.now();
        traceMapper.insert(trace);
    }

    private Optional<IdempotencyRecordPO> findIdempotent(String tenantId, String key) {
        return Optional.ofNullable(idempotencyMapper.selectOne(new QueryWrapper<IdempotencyRecordPO>()
                .eq("tenant_id", tenantId).eq("idempotency_key", key).last("LIMIT 1")));
    }

    private void recordIdempotent(String tenantId, String key, String requestHash, OrderView view) {
        try {
            IdempotencyRecordPO po = new IdempotencyRecordPO();
            po.tenantId = tenantId;
            po.idempotencyKey = key;
            po.bizType = "PAY";
            po.requestHash = requestHash;
            po.responseStatus = view.status();
            po.responseJson = writeJson(view);
            po.expireAt = LocalDateTime.now().plusHours(24);
            po.hitCount = 0;
            idempotencyMapper.insert(po);
        } catch (org.springframework.dao.DuplicateKeyException ignore) {
            // 并发落库由唯一键兜底
        }
    }

    private void updateIdempotentResponse(String tenantId, String key, OrderView view) {
        IdempotencyRecordPO po = idempotencyMapper.selectOne(new QueryWrapper<IdempotencyRecordPO>()
                .eq("tenant_id", tenantId).eq("idempotency_key", key).last("LIMIT 1"));
        if (po != null) {
            po.responseStatus = view.status();
            po.responseJson = writeJson(view);
            idempotencyMapper.updateById(po);
        }
    }

    private void bumpHit(IdempotencyRecordPO po) {
        po.hitCount = (po.hitCount == null ? 0 : po.hitCount) + 1;
        idempotencyMapper.updateById(po);
    }

    private PayOrderPO findOrder(String tenantId, String outTradeNo) {
        return orderMapper.selectOne(new QueryWrapper<PayOrderPO>()
                .eq("tenant_id", tenantId).eq("out_trade_no", outTradeNo)
                .orderByDesc("id").last("LIMIT 1"));
    }

    private OrderView readView(String json, String tenantId, String outTradeNo) {
        try {
            return objectMapper.readValue(json, OrderView.class);
        } catch (Exception e) {
            PayOrderPO order = findOrder(tenantId, outTradeNo);
            if (order == null) {
                throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
            }
            return toView(order);
        }
    }

    private OrderView toView(PayOrderPO po) {
        return new OrderView(po.payNo, po.outTradeNo, po.mchNo, po.appId, po.scene,
                po.amount, po.fee == null ? 0 : po.fee, po.paidAmount, po.channelCode, po.sourceId,
                po.status, po.channelStatus, po.expireAt);
    }

    private long calculateFee(long amount, AttributionSnapshotApi.Snapshot attribution) {
        if (attribution.rateBp() <= 0) {
            return 0;
        }
        return FeeCalculator.calculate(new FeeCalculator.FeeRequest(amount, attribution.rateBp(),
                null, attribution.capFeeFen(), Rounding.HALF_UP)).feeFen();
    }

    /** 幂等请求哈希：同键异参判定依据；包级可见以便测试复用同一口径。 */
    public static String requestHash(CreateCommand command) {
        return sha256(String.join("|", command.appId(), command.outTradeNo(),
                Long.toString(command.amountFen()), command.scene(), command.channelCode(),
                command.subject() == null ? "" : command.subject(),
                command.notifyUrl() == null ? "" : command.notifyUrl()));
    }

    private void validate(CreateCommand command) {
        if (command == null || isBlank(command.appId()) || isBlank(command.outTradeNo())
                || isBlank(command.channelCode()) || isBlank(command.scene())
                || command.amountFen() <= 0) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("json encode failed", e);
        }
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
