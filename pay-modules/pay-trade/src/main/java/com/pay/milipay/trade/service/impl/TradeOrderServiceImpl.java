package com.pay.milipay.trade.service.impl;

import com.pay.milipay.trade.domain.statemachine.PaymentStateMachine;

import com.pay.milipay.trade.repository.Query;
import com.pay.milipay.trade.repository.Update;
import com.pay.milipay.trade.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.adapters.spi.ChannelApiLogContext;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.attribution.AttributionSnapshotApi;
import com.pay.milipay.contracts.channel.ChannelAdapterProviderApi;
import com.pay.milipay.contracts.merchant.AppCredentialApi;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.contracts.risk.RiskApi;
import com.pay.milipay.contracts.route.RouteApi;
import com.pay.milipay.contracts.notify.NotifyApi;
import com.pay.milipay.kernel.channel.ChannelState;
import com.pay.milipay.kernel.money.FeeCalculator;
import com.pay.milipay.kernel.money.Rounding;
import com.pay.milipay.trade.repository.model.IdempotencyRecordPO;
import com.pay.milipay.trade.repository.model.OrderAttributionSnapshotPO;
import com.pay.milipay.trade.repository.model.PayOrderPO;
import com.pay.milipay.trade.repository.model.PayOrderTracePO;
import com.pay.milipay.trade.repository.model.RouteDecisionLogPO;
import com.pay.milipay.trade.repository.IdempotencyRecordRepository;
import com.pay.milipay.trade.repository.OrderAttributionSnapshotRepository;
import com.pay.milipay.trade.repository.PayOrderRepository;
import com.pay.milipay.trade.repository.PayOrderTraceRepository;
import com.pay.milipay.trade.repository.RouteDecisionLogRepository;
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
public class TradeOrderServiceImpl implements TradeOrderService, com.pay.milipay.contracts.trade.TradeQueryApi {

    private static final Logger log = LoggerFactory.getLogger(TradeOrderServiceImpl.class);

    private final PayOrderRepository orderMapper;
    private final PayOrderTraceRepository traceMapper;
    private final OrderAttributionSnapshotRepository attributionMapper;
    private final RouteDecisionLogRepository routeLogMapper;
    private final IdempotencyRecordRepository idempotencyMapper;
    private final AppCredentialApi appCredentialApi;
    private final MerchantQueryApi merchantQueryApi;
    private final RiskApi riskApi;
    private final RouteApi routeApi;
    private final AttributionSnapshotApi attributionSnapshotApi;
    private final Map<String, ChannelAdapter> adapters;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;
    private final org.springframework.beans.factory.ObjectProvider<NotifyApi> notifyApiProvider;
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.GovernApi>
            governApiProvider;
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.limit.LimitPolicyApi>
            limitPolicyApiProvider;
    /** F03：金额不一致/缺金额时进异常池（不改变订单状态）。 */
    private final AbnormalPoolService abnormalPoolService;

    /** CHN-03：号源容量预占为可选依赖；未启用时不影响下单。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.contracts.channel.CapacityReservationApi capacityReservationApi;

    /** B-02：号源级凭证；未装配（如单测）时回落进程内适配器。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.contracts.channel.ChannelCredentialApi channelCredentialApi;

    /** 场景路径按 mode 取；未装配时适配器 ready=false，下单前置拒绝。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.contracts.channel.ChannelApiConfigApi channelApiConfigApi;

    /** M08：按“下单时那个号源”装配适配器；未装配（单测）时回落进程内全局适配器。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ChannelAdapterProviderApi channelAdapterProvider;

    /** S06：按单查单梯度；未装配（单测）时保持原扫描行为。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.trade.service.QueryScheduleService queryScheduleService;
    /** §6.9 限制新增（风险处置）只读查询；未装配时不影响既有交易。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.merchant.MerchantRestrictionQueryApi> restrictionProvider;

    /** P-D1：商户×渠道×号源映射台账；未装配（单测/过渡期）时跳过四方一致校验。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.contracts.channel.ChannelMerchantMappingApi channelMerchantMappingApi;

    /** 适配器工厂：按号源凭证构造实例，禁止按渠道取全局单例（§4.12.3）。 */
    private final com.pay.milipay.adapters.factory.ChannelAdapterFactory adapterFactory =
            AdapterFactoryHolder.get();

    /** M04：平台回调入口基地址；发给渠道的 notify_url 一律由平台生成。 */
    @org.springframework.beans.factory.annotation.Value("${pay.trade.callback-base-url:}")
    private String callbackBaseUrl;

    /** M06：网关随配置切换（按号源装配路径同样生效）。 */
    @org.springframework.beans.factory.annotation.Value("${pay.channel.wxpay.base-url:https://api.mch.weixin.qq.com}")
    private String wxBaseUrl;

    @org.springframework.beans.factory.annotation.Value("${pay.channel.alipay.gateway:https://openapi.alipay.com/gateway.do}")
    private String alipayGateway;

    @org.springframework.beans.factory.annotation.Value("${pay.channel.alipay.sandbox-gateway:}")
    private String alipaySandboxGateway;

    /** S13：平台服务器出口 IP，微信 V2 付款码 spbill_create_ip（不是用户 IP，V201）。 */
    @org.springframework.beans.factory.annotation.Value("${pay.trade.server-egress-ip:}")
    private String serverEgressIp;

    public TradeOrderServiceImpl(PayOrderRepository orderMapper, PayOrderTraceRepository traceMapper,
                             OrderAttributionSnapshotRepository attributionMapper,
                             RouteDecisionLogRepository routeLogMapper,
                             IdempotencyRecordRepository idempotencyMapper,
                             AppCredentialApi appCredentialApi, MerchantQueryApi merchantQueryApi,
                             RiskApi riskApi, RouteApi routeApi,
                             AttributionSnapshotApi attributionSnapshotApi,
                             List<ChannelAdapter> adapterList,
                             TransactionTemplate transactionTemplate, ObjectMapper objectMapper,
                             org.springframework.beans.factory.ObjectProvider<NotifyApi> notifyApiProvider,
                             org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.GovernApi>
                                     governApiProvider,
                             org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.limit.LimitPolicyApi>
                                     limitPolicyApiProvider,
                             AbnormalPoolService abnormalPoolService) {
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
        this.governApiProvider = governApiProvider;
        this.limitPolicyApiProvider = limitPolicyApiProvider;
        this.abnormalPoolService = abnormalPoolService;
    }

    /**
     * 创建支付单并调用渠道。
     *
     * @param command 下单命令
     * @return 首次/当前订单快照
     */
    public OrderView create(CreateCommand command) {
        validate(command);
        validateBizType(command);
        AppCredentialApi.AppSnapshot app = appCredentialApi.find(command.appId())
                .filter(a -> "ACTIVE".equalsIgnoreCase(a.status()))
                .orElseThrow(() -> new BizException(CommonErrorCode.APP_NOT_FOUND));
        MerchantQueryApi.MerchantSnapshot mch = merchantQueryApi.find(app.tenantId(), app.mchNo())
                .filter(m -> "ACTIVE".equalsIgnoreCase(m.status()))
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND,
                        "商户不存在或未开通"));
        // §9.1 #4/#5 / §9.2：幂等属于 §9.2 层，命中即直接返回既有快照，
        // 不再走 F08 服务商状态 / F14 商户报备等状态校验（P1-2）——12 项校验只针对新落单
        // （含重付新 attempt），与"重复请求返回处理中最新快照 / 已成功返回首次成功快照"不冲突。
        String requestHash = requestHash(command);

        Optional<IdempotencyRecordPO> idem = findIdempotent(app.tenantId(), app.mchNo(), command.outTradeNo());
        boolean reattempt = false;
        int attemptNo = 1;
        if (idem.isPresent()) {
            if (!idem.get().requestHash.equals(requestHash)) {
                throw new BizException(CommonErrorCode.PAY_IDEMPOTENT_CONFLICT);
            }
            bumpHit(idem.get());
            // S05 / 裁决 18：失败或关闭且从未成功过 → 允许同单号新落一张支付单
            PayOrderPO latestOrder = findOrder(app.tenantId(), app.mchNo(), command.outTradeNo());
            boolean failedOrClosed = latestOrder != null && latestOrder.status != null
                    && ("FAILED".equalsIgnoreCase(latestOrder.status)
                        || "CLOSED".equalsIgnoreCase(latestOrder.status));
            if (latestOrder == null || !failedOrClosed
                    || orderMapper.countSuccessByOutTradeNo(app.tenantId(), command.outTradeNo()) != 0) {
                return replayView(idem.get(), app.tenantId(), command.outTradeNo());
            }
            // P1-12：重付并发防护——
            // ① 在途判定：幂等记录 attempt 已领先于最新落单 attempt 且记录刚更新过 →
            //    有并发重付已抢占尚未落单，按重放处理，不再推进（避免两个重付各落一单双扣）；
            // ② 条件推进：UPDATE ... WHERE attempt_no = 期望值 原子抢占新 attempt，只有一个赢家；
            // ③ 抢占失败：并发竞争，重读最新幂等记录按在途重放/拒绝。
            int recordAttempt = idem.get().attemptNo == null ? 1 : idem.get().attemptNo;
            int persistedAttempt = latestOrder.attemptNo == null ? 1 : latestOrder.attemptNo;
            if (recordAttempt > persistedAttempt
                    && (idem.get().updatedAt == null
                        || idem.get().updatedAt.isAfter(LocalDateTime.now().minusMinutes(10)))) {
                return replayView(idem.get(), app.tenantId(), command.outTradeNo());
            }
            if (idempotencyMapper.tryAdvanceAttempt(app.tenantId(), app.mchNo(),
                    command.outTradeNo(), recordAttempt) == 0) {
                IdempotencyRecordPO raced = findIdempotent(app.tenantId(), app.mchNo(),
                        command.outTradeNo()).orElse(null);
                if (raced != null && raced.attemptNo != null && raced.attemptNo > recordAttempt) {
                    return replayView(raced, app.tenantId(), command.outTradeNo());
                }
                throw new BizException(CommonErrorCode.PAY_IDEMPOTENT_CONFLICT, "重付并发冲突，请重试");
            }
            reattempt = true;
            attemptNo = recordAttempt + 1;
        } else {
            // 崩溃恢复：订单已落但幂等记录缺失时，返回已有单，不重复下单；
            // attempt 以已有单为准（S05：不得把第 N 次尝试写成第 1 次）。
            PayOrderPO existing = findOrder(app.tenantId(), app.mchNo(), command.outTradeNo());
            if (existing != null) {
                OrderView view = toView(existing);
                recordIdempotent(app.tenantId(), app.mchNo(), command.outTradeNo(), requestHash,
                        view, existing.attemptNo == null ? 1 : existing.attemptNo, false);
                return view;
            }
        }
        // §9.1 #6：平台单笔上限（幂等之后、其余校验之前）；商户/监管/渠道限额在 §9.1 #11。
        assertPlatformSingleLimit(command.amountFen());
        // §6.9「限制新增」：只冻结新交易入口；存量交易、退款、对账照常。
        assertNotRestricted(app, null);
        // §9.1 #8（F08）：间连商户必须检查服务商状态；服务商停用/清退后名下商户不得下新单。
        // （P1-2：本校验只拦新落单；幂等命中已在上方短路返回。原先位于资料完整之后，
        // 按主文档 #8→#9 顺序上移，拒绝集合不变。）
        if (mch.spNo() != null && !mch.spNo().isBlank() && !"0".equals(mch.spNo())) {
            String spStatus = merchantQueryApi.spStatus(mch.spNo()).orElse(null);
            if (spStatus != null && !"ENABLED".equalsIgnoreCase(spStatus)) {
                throw new BizException(CommonErrorCode.SP_SUSPENDED,
                        "服务商已停用: " + mch.spNo());
            }
        } else if (!merchantQueryApi.signedAndActive(app.tenantId(), app.mchNo())) {
            // S04 ⑥：直连商户必须先完成渠道签约且协议在有效期内，否则不得下单。
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "直连商户未签约或协议已过期: " + app.mchNo());
        }
        // 07-5 §3.1 第 9 项：商户资料完整（类目/接入模式缺失不能路由或计费）——仅新落单需要
        if (mch.categoryCode() == null || mch.categoryCode().isBlank()
                || mch.entryMode() == null || mch.entryMode().isBlank()) {
            throw new BizException(CommonErrorCode.MCH_INFO_INCOMPLETE,
                    "商户资料不完整：缺少经营类目或接入模式");
        }
        // S04/§6.12.3 过期处置（39 号清单遗留 4）：存在过期资质限制新增交易（同属 #9 商户资料校验段；
        // 契约未实现/查询缺失返回 false，不误杀正常交易）。
        if (merchantQueryApi.hasExpiredQualification(app.tenantId(), app.mchNo())) {
            throw new BizException(CommonErrorCode.MCH_INFO_INCOMPLETE, "存在过期资质，限制新增交易");
        }
        // F14④ + P-D1：间连商户（sp_no 非空且非 "0"）必须已完成渠道报备才能下单。
        // P1-7（台账为准口径）：台账存在（任意状态）→ 以台账为准，无 ACTIVE 台账
        // （FROZEN/REVOKED/EXPIRED 等）即拒绝，不再回退 mch_profile；
        // 台账完全无记录 → 回退 mch_profile.report_status=REPORTED（过渡期，注释保留）。
        String spNo = mch.spNo();
        if (spNo != null && !spNo.isBlank() && !"0".equals(spNo)) {
            boolean reported;
            if (channelMerchantMappingApi != null) {
                boolean ledgerExists = channelMerchantMappingApi.findLatestMapping(
                        app.tenantId(), app.mchNo(), command.channelCode(), null).isPresent();
                reported = ledgerExists
                        ? channelMerchantMappingApi.hasActiveMapping(app.tenantId(), app.mchNo(),
                                command.channelCode())
                        : "REPORTED".equalsIgnoreCase(mch.reportStatus());
            } else {
                reported = "REPORTED".equalsIgnoreCase(mch.reportStatus());
            }
            if (!reported) {
                throw new BizException(CommonErrorCode.MCH_CHANNEL_NOT_REPORTED,
                        "商户渠道报备未完成，暂不可交易");
            }
        }
        // P1-12：限额校验必须在幂等命中之后，重试不得被限额误拒。
        assertPreRouteLimits(app.tenantId(), app.mchNo(), command.amountFen());

        RouteApi.RouteDecision route = routeApi.decide(new RouteApi.RouteCommand(app.tenantId(),
                app.mchNo(), command.channelCode(), command.scene(), mch.categoryCode(),
                command.amountFen(), command.outTradeNo()));
        if (!route.ok()) {
            // §8.3 四分因：按路由聚合原因映射为分立错误码，不得统一 NO_ROUTE；原因 message 保留。
            throw new BizException(routeErrorCode(route.noRouteReason()),
                    "路由不可用: " + (route.noRouteReason() == null ? "UNKNOWN" : route.noRouteReason()));
        }
        // 路由选中的号源可能属于另一渠道：必须用决策回填的渠道取适配器（F-10）。
        String channelCode = route.selectedChannelCode() == null
                ? command.channelCode() : route.selectedChannelCode();
        // §6.9：号源档限制新增（路由选中后按具体号源校验，只拦新单）。
        assertNotRestricted(app, route.selectedSource());
        // 16 §3：渠道层限额与监管/商户/号源取严。
        assertChannelLimit(channelCode, command.amountFen(), app.tenantId(), app.mchNo());
        // §4.12.3 / M02：凭证登记在"号源归属租户"（服务商）名下，不能用商户租户查；
        // 路由未回填归属租户时必须拒绝，不回落商户租户（否则间连商户真实模式一单也下不了）。
        String sourceOwnerTenantId = route.selectedSourceOwnerTenantId();
        if (sourceOwnerTenantId == null || sourceOwnerTenantId.isBlank()) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY,
                    "路由未回填号源归属租户");
        }
        String reservedSource = route.selectedSource();
        ChannelAdapter adapter;
        try {
            assertMappingConsistent(app.tenantId(), app.mchNo(), channelCode, reservedSource,
                    command.scene(), command.openIdAppId(), sourceOwnerTenantId);
            adapter = resolver().resolve(channelCode, sourceOwnerTenantId, reservedSource,
                    app.mchNo(), app.tenantId());
        } catch (AdapterNotReadyException e) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY, e.getMessage());
        }
        if (!adapter.ready()) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY,
                    "渠道适配器凭据未配置: " + channelCode);
        }
        // M03：JSAPI 付款人 openid 所属 AppID 必须与号源 sp_appid/sub_appid 配套
        if ("JSAPI".equals(command.scene())) {
            resolver().validatePayerAppId(channelCode, sourceOwnerTenantId, reservedSource,
                    command.openIdAppId());
        }
        // P1-14：成本快照与归属校验前置——预占之后只剩渠道调用与落单，
        // 预占成功后的任何失败路径都必须释放预占（下方 released 标志保证恰好释放一次）。
        AttributionSnapshotApi.Snapshot attribution = attributionSnapshotApi.resolve(
                        new AttributionSnapshotApi.Query(app.tenantId(), app.mchNo(), command.appId(),
                                channelCode, route.selectedSource()))
                .orElseThrow(() -> new BizException(CommonErrorCode.MCH_INFO_INCOMPLETE,
                        "成本/费率版本缺失，无法冻结归属快照"));
        // 07-5 §3.1 第 7 项：商务归属服务商 = 技术路由（成本版本）归属服务商。
        // 用真实归属字段比较，不再拿回显渠道与自身比较（P1-12）。
        String bizOwner = attribution.bizOwner() == null ? "0" : attribution.bizOwner();
        String routeOwner = attribution.routeOwner() == null ? "0" : attribution.routeOwner();
        if (!bizOwner.equals(routeOwner)) {
            throw new BizException(CommonErrorCode.MCH_INFO_INCOMPLETE,
                    "商务归属 " + bizOwner + " 与技术路由归属 " + routeOwner + " 不一致");
        }

        // §9.1 #12：风控是下单前置最后一道校验（在归属一致 #7 / 场景开通 #10 / 限额 #11 之后），
        // 原先位于路由之前属于顺序颠倒，按主文档固定顺序移到落单前。
        RiskApi.RiskDecision risk = riskApi.evaluate(new RiskApi.RiskRequest(app.tenantId(), app.mchNo(),
                null, command.scene(), command.amountFen(), null, null, null, LocalDateTime.now(), 0));
        if (!risk.passed()) {
            throw new BizException(CommonErrorCode.RISK_REJECTED,
                    risk.rejected() ? "风控拒绝: " + risk.reason() : "风控转人工复核");
        }

        boolean capacityReserved = reserveCapacity(reservedSource, command.amountFen());
        java.util.concurrent.atomic.AtomicBoolean capacityReleased =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        OrderView committed;
        try {
            String payNo = "PAY" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
            long fee = calculateFee(command.amountFen(), attribution);
            OrderView initial = new OrderView(payNo, command.outTradeNo(), app.mchNo(), command.appId(),
                    command.scene(), command.amountFen(), fee, null, channelCode, route.selectedSource(),
                    "INIT", null, LocalDateTime.now().plusMinutes(30), null, LocalDateTime.now(),
                    java.util.Map.of(), null, attemptNo, null);

            try {
                persistOrder(command, app, mch, route, attribution, initial, requestHash,
                        attemptNo, reattempt);
            } catch (BizException e) {
                // 并发同键：唯一键兜底后重读幂等记录，返回首次快照。
                if (CommonErrorCode.PAY_IDEMPOTENT_CONFLICT.code().equals(e.errorCode().code())) {
                    Optional<IdempotencyRecordPO> raced = findIdempotent(app.tenantId(), app.mchNo(),
                            command.outTradeNo());
                    if (raced.isPresent()) {
                        releaseCapacity(capacityReserved, reservedSource, command.amountFen());
                        capacityReleased.set(true);
                        return replayView(raced.get(), app.tenantId(), command.outTradeNo());
                    }
                }
                throw e;
            }
            // H5 客户端 IP 从可信首跳恢复；非 H5 场景为空（不参与 payload）。
            String clientIp = ClientIpResolver.resolveForScene(command.scene(), command.clientIp());
            ChannelAdapter.PayResult payResult = callChannel(adapter, command, payNo,
                    reservedSource, clientIp);
            ChannelState state = payResult.state();
            if (state == ChannelState.FAILED || state == ChannelState.SYSTEM_ERROR) {
                releaseCapacity(capacityReserved, reservedSource, command.amountFen());
                capacityReleased.set(true);
            }
            // OPS-02：状态落库、轨迹、幂等快照与 Outbox 事件同一事务，避免提交后进程崩溃丢事件。
            // P1-14：收敛事务抛出 → 外层 catch 释放预占（成功路径不释放，交由 confirmCapacity 确认）。
            java.util.concurrent.atomic.AtomicReference<OrderView> committedRef =
                    new java.util.concurrent.atomic.AtomicReference<>(initial);
            transactionTemplate.executeWithoutResult(status -> {
                OrderView view = applyChannelState(initial, payResult, app.tenantId(),
                        payResult.orderAmountFen(), adapter.simulationMode());
                updateIdempotentResponse(app.tenantId(), app.mchNo(), command.outTradeNo(), view);
                publishOrderEvent(view, app.tenantId());
                committedRef.set(view);
            });
            committed = committedRef.get();
        } catch (RuntimeException e) {
            if (capacityReleased.compareAndSet(false, true)) {
                releaseCapacity(capacityReserved, reservedSource, command.amountFen());
            }
            throw e;
        }
        confirmCapacity(committed);
        return committed;
    }

    /** CHN-03：支付成功后确认号源用量；确认失败只告警，不回滚已成功的支付。 */
    private void confirmCapacity(OrderView view) {
        if (view == null || !"SUCCESS".equals(view.status())
                || capacityReservationApi == null || isBlank(view.sourceNo())) {
            return;
        }
        try {
            capacityReservationApi.confirm(view.sourceNo(), view.amount(), view.payNo());
        } catch (RuntimeException e) {
            log.warn("capacity confirm failed payNo={} source={}", view.payNo(), view.sourceNo(), e);
        }
    }

    @Override
    public java.util.Optional<com.pay.milipay.contracts.trade.TradeQueryApi.PaySnapshot> find(
            String tenantId, String payNo) {
        PayOrderPO po = orderMapper.selectOne(new Query<PayOrderPO>()
                .eq("tenant_id", tenantId).eq("pay_no", payNo).last("LIMIT 1"));
        if (po == null) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(new com.pay.milipay.contracts.trade.TradeQueryApi.PaySnapshot(
                po.payNo, po.tenantId, po.mchNo, po.channelCode, po.amount,
                po.paidAmount == null ? 0 : po.paidAmount, po.status, po.sourceId));
    }

    @Override
    public String channelOrderNoOf(String tenantId, String payNo) {
        if (tenantId == null || tenantId.isBlank() || payNo == null || payNo.isBlank()) {
            return null;
        }
        PayOrderPO po = orderMapper.selectOne(new Query<PayOrderPO>()
                .eq("tenant_id", tenantId).eq("pay_no", payNo).last("LIMIT 1"));
        return po == null ? null : po.channelOrderNo;
    }

    /**
     * 在途支付单计数（§4.10.1 渠道下线前置、§5.5.2 在途清单）。
     *
     * <p>只算 PAYING / UNKNOWN：这两个状态的钱可能还在渠道侧，关渠道或停主体时
     * 必须逐笔有人认领；SUCCESS/FAILED/CLOSED 是终态，不影响入口冻结。</p>
     */
    @Override
    public long countInFlight(String tenantId, String mchNo) {
        if (tenantId == null || tenantId.isBlank()) {
            return 0L;
        }
        Query<PayOrderPO> query = new Query<PayOrderPO>()
                .eq("tenant_id", tenantId)
                .in("status", java.util.List.of("PAYING", "UNKNOWN"));
        if (mchNo != null && !mchNo.isBlank()) {
            query.eq("mch_no", mchNo);
        }
        Long count = orderMapper.selectCount(query);
        return count == null ? 0L : count;
    }

    /**
     * S01 前置：按号源统计在途单（PAYING / UNKNOWN）。
     * {@code pay_order.source_id} 全局唯一，按号源过滤天然覆盖其下所有商户租户；
     * {@code ownerTenantId} 为号源归属租户，仅作语义，不参与谓词。
     */
    @Override
    public long countInFlightBySource(String ownerTenantId, String sourceNo) {
        if (sourceNo == null || sourceNo.isBlank()) {
            return 0L;
        }
        Query<PayOrderPO> query = new Query<PayOrderPO>()
                .eq("source_id", sourceNo)
                .in("status", java.util.List.of("PAYING", "UNKNOWN"));
        Long count = orderMapper.selectCount(query);
        return count == null ? 0L : count;
    }

    /** 对账回填归属：pay_no 全局唯一，按单号反查租户/商户。 */
    @Override
    public java.util.Optional<com.pay.milipay.contracts.trade.TradeQueryApi.PaySnapshot> findByPayNo(
            String payNo) {
        if (payNo == null || payNo.isBlank()) {
            return java.util.Optional.empty();
        }
        PayOrderPO po = orderMapper.selectOne(new Query<PayOrderPO>()
                .eq("pay_no", payNo).last("LIMIT 1"));
        if (po == null) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(new com.pay.milipay.contracts.trade.TradeQueryApi.PaySnapshot(
                po.payNo, po.tenantId, po.mchNo, po.channelCode, po.amount,
                po.paidAmount == null ? 0 : po.paidAmount, po.status, po.sourceId));
    }

    /** S08：对账用平台侧交易行（业务日期 + 渠道；仅成功单，金额分）。 */
    @Override
    public java.util.List<com.pay.milipay.contracts.trade.TradeQueryApi.ReconLine> reconLines(
            java.time.LocalDate settleDate, String channelCode) {
        if (settleDate == null || channelCode == null || channelCode.isBlank()) {
            return java.util.List.of();
        }
        java.time.LocalDateTime from = settleDate.atStartOfDay();
        java.time.LocalDateTime to = from.plusDays(1);
        java.util.List<PayOrderPO> rows = orderMapper.selectList(new Query<PayOrderPO>()
                .eq("channel_code", channelCode)
                .eq("status", "SUCCESS")
                .ge("paid_at", from)
                .lt("paid_at", to));
        return rows.stream().map(po -> new com.pay.milipay.contracts.trade.TradeQueryApi.ReconLine(
                        po.tenantId, po.mchNo, po.payNo, po.outTradeNo, po.channelOrderNo,
                        po.amount == null ? 0L : po.amount, po.fee == null ? 0L : po.fee, po.status))
                .toList();
    }

    @Override
    public void markRefunded(String tenantId, String payNo, boolean full) {
        PayOrderPO po = orderMapper.selectOne(new Query<PayOrderPO>()
                .eq("tenant_id", tenantId).eq("pay_no", payNo).last("LIMIT 1"));
        if (po == null) {
            return;
        }
        String next = full ? "REFUNDED" : "PARTIAL_REFUNDED";
        if (next.equals(po.status)) {
            return;
        }
        com.pay.milipay.kernel.state.TransitionDecision decision =
                PaymentStateMachine.transitionTo(
                        com.pay.milipay.trade.domain.statemachine.PaymentState.valueOf(po.status), next);
        if (!decision.allowed()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "退款状态流转非法: " + po.status + " -> " + next);
        }
        recordTrace(po, decision.nextState(), null, "SYSTEM");
        po.status = decision.nextState();
        updateOrder(po);
    }

    /** 查单：按平台单号或商户单号，必须带租户。 */
    public OrderView query(QueryCommand command) {
        if (command == null || command.tenantId() == null || command.tenantId().isBlank()
                || (command.payNo() == null && command.outTradeNo() == null)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        PayOrderPO po = command.payNo() != null
                ? orderMapper.selectOne(new Query<PayOrderPO>()
                .eq("tenant_id", command.tenantId()).eq("pay_no", command.payNo()).last("LIMIT 1"))
                : findOrder(command.tenantId(), command.mchNo(), command.outTradeNo());
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        OrderView view = toView(po);
        return new OrderView(view.payNo(), view.outTradeNo(), view.mchNo(), view.appId(),
                view.scene(), view.amount(), view.fee(), view.paidAmount(), view.channelCode(),
                view.sourceNo(), view.status(), view.channelStatus(), view.expireAt(),
                view.paidAt(), view.createdAt(), view.payParams(), view.channelOrderNo(),
                view.attemptNo(), attemptCountOf(po));
    }

    /**
     * §9.9.3/§9.9.4：交易记录管理面查询。
     *
     * <p>规则：时间范围二选一（默认近 7 天）、单次 ≤92 天；分页默认 20 上限 200；
     * total &gt; 10000 自动切游标（时间 + 主键）；排序白名单
     * 交易时间/金额/状态；查询超过 5s 返回“条件过宽，请缩小时间范围”。</p>
     */
    @Override
    public SearchResult search(TradeSearchQuery query, int page, int pageSize) {
        if (query == null || isBlank(query.tenantId)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "缺少租户，拒绝跨租户查询");
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime from = query.from == null ? now.minusDays(7) : query.from;
        LocalDateTime to = query.to == null ? now : query.to;
        if (!from.isBefore(to)) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "时间范围非法：开始必须早于结束");
        }
        if (java.time.Duration.between(from, to).toDays() > 92) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "时间范围上限 92 天");
        }
        query.from = from;
        query.to = to;
        query.timeField = "COMPLETE".equalsIgnoreCase(query.timeField) ? "COMPLETE" : "TRADE";
        if (query.orderBy == null) {
            query.orderBy = "TRADE_TIME";
        }
        String orderBy = query.orderBy.toUpperCase(java.util.Locale.ROOT);
        if (!java.util.Set.of("TRADE_TIME", "AMOUNT", "STATUS").contains(orderBy)) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "排序仅支持交易时间/金额/状态");
        }
        query.orderBy = orderBy;
        int current = Math.max(1, page);
        int size = pageSize < 1 ? PageResult.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, PageResult.MAX_PAGE_SIZE);
        long start = System.nanoTime();
        long total = orderMapper.searchCount(query);
        boolean cursorMode = total > 10_000L;
        query.cursorMode = cursorMode;
        query.asc = false;
        if (cursorMode) {
            query.limit = size;
        } else {
            query.limit = size;
            query.cursorTime = null;
            query.cursorId = null;
        }
        List<PayOrderPO> rows;
        if (cursorMode) {
            rows = orderMapper.search(query);
        } else {
            // 非游标模式：XML 不支持 OFFSET，借 limit 多取后裁剪（上限 10000，代价可接受）。
            query.limit = (current - 1) * size + size;
            rows = orderMapper.search(query);
            int startIndex = Math.min((current - 1) * size, rows.size());
            rows = rows.subList(startIndex, rows.size());
        }
        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
        if (elapsedMs > 5_000L) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "条件过宽，请缩小时间范围");
        }
        java.util.Map<String, Integer> counts = attemptCountsOf(query.tenantId, rows);
        List<OrderView> list = rows.stream().map(po -> {
            OrderView view = toView(po);
            return new OrderView(view.payNo(), view.outTradeNo(), view.mchNo(), view.appId(),
                    view.scene(), view.amount(), view.fee(), view.paidAmount(), view.channelCode(),
                    view.sourceNo(), view.status(), view.channelStatus(), view.expireAt(),
                    view.paidAt(), view.createdAt(), view.payParams(), view.channelOrderNo(),
                    view.attemptNo(), counts.get(view.outTradeNo() + "|" + view.mchNo()));
        }).toList();
        String nextCursor = null;
        boolean hasMore;
        if (cursorMode) {
            hasMore = !rows.isEmpty();
            if (hasMore) {
                PayOrderPO last = rows.get(rows.size() - 1);
                nextCursor = last.createdAt + "|" + last.id;
            }
        } else {
            hasMore = (long) current * size < total;
        }
        return new SearchResult(list, total, hasMore, nextCursor, cursorMode);
    }

    /**
     * §11.2 状态不符修正：只修正支付单业务状态 + 追加状态轨迹。
     *
     * <p>不改对账批次、对账明细、差异记录本身；轨迹 source=RECON、reason_code 固定
     * {@code RECON_STATUS_FIX}（证据引用写入轨迹的 channelStatus 说明位，避免新增列）。</p>
     */
    @Override
    public OrderView correctStatus(String tenantId, String payNo, String targetStatus,
                                   String reasonCode, String evidenceRef, String operator) {
        if (isBlank(tenantId) || isBlank(payNo) || isBlank(targetStatus)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        PayOrderPO po = orderMapper.selectOne(new Query<PayOrderPO>()
                .eq("tenant_id", tenantId).eq("pay_no", payNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        String target = targetStatus.trim().toUpperCase(java.util.Locale.ROOT);
        if (target.equals(po.status)) {
            return toView(po);
        }
        com.pay.milipay.kernel.state.TransitionDecision decision;
        try {
            decision = PaymentStateMachine.transitionTo(
                    com.pay.milipay.trade.domain.statemachine.PaymentState.valueOf(po.status), target);
        } catch (RuntimeException e) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "状态修正目标不合法: " + target);
        }
        if (!decision.allowed()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "状态修正流转非法: " + po.status + " -> " + target);
        }
        transactionTemplate.executeWithoutResult(status -> {
            PayOrderPO locked = orderMapper.selectOne(new Query<PayOrderPO>()
                    .eq("tenant_id", tenantId).eq("pay_no", payNo).last("LIMIT 1 FOR UPDATE"));
            if (locked == null) {
                throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
            }
            PayOrderTracePO trace = new PayOrderTracePO();
            trace.payNo = locked.payNo;
            trace.tenantId = locked.tenantId;
            trace.fromStatus = locked.status;
            trace.toStatus = decision.nextState();
            trace.source = "RECON";
            trace.reasonCode = isBlank(reasonCode) ? "RECON_STATUS_FIX" : reasonCode;
            trace.channelStatus = evidenceRef;
            trace.operator = operator;
            trace.occurredAt = LocalDateTime.now();
            traceMapper.insert(trace);
            locked.status = decision.nextState();
            if (updateOrder(locked) == 0) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "状态修正并发冲突，请重试");
            }
        });
        return query(new QueryCommand(tenantId, payNo, null));
    }

    /** 平台交易列表：按租户/商户/状态/单号过滤，分页上限 100。 */
    public PageResult<OrderView> page(String tenantId, String payNo, String outTradeNo,
                                      String mchNo, String status, int page, int pageSize) {
        return pageOrders(tenantId, payNo, outTradeNo, mchNo, status, null, page, pageSize);
    }

    /**
     * S06：带渠道态筛选的交易列表（§3.12）。{@code channelStatus} 非空时与 {@code status}
     * 为 AND 组合，支持 {@code status='PAYING' AND channel_status='UNKNOWN'} 查"渠道未知"单。
     * 排序保持业务时间倒序 + 主键倒序兜底；同商户单号的多张支付单按行展示各自
     * {@code attempt_no}，并附同单号总尝试数 {@code attempt_count}（§9.9 展示口径，
     * 不做物理归组分页）。
     */
    @Override
    public PageResult<OrderView> pageOrders(String tenantId, String payNo, String outTradeNo,
                                            String mchNo, String status, String channelStatus,
                                            int page, int pageSize) {
        if (tenantId == null || tenantId.isBlank()) {
            // B4A-P2-4：tenant 空必须拒绝，禁止退化为跨租户全量。
            throw new BizException(CommonErrorCode.PARAM_MISSING, "缺少租户，拒绝跨租户查询");
        }
        int current = Math.max(1, page);
        int size = pageSize < 1 ? PageResult.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, PageResult.MAX_PAGE_SIZE);
        Query<PayOrderPO> query = new Query<>();
        query.eq("tenant_id", tenantId);
        if (mchNo != null && !mchNo.isBlank()) query.eq("mch_no", mchNo);
        if (status != null && !status.isBlank()) query.eq("status", status);
        if (channelStatus != null && !channelStatus.isBlank()) query.eq("channel_status", channelStatus);
        if (payNo != null && !payNo.isBlank()) query.eq("pay_no", payNo);
        if (outTradeNo != null && !outTradeNo.isBlank()) query.eq("out_trade_no", outTradeNo);
        long total = orderMapper.selectCount(query);
        // S10：默认排序 created_at DESC, id DESC（同类记录按创建时间稳定排序）。
        query.orderByDesc("created_at", "id")
                .last("LIMIT " + size + " OFFSET " + (long) (current - 1) * size);
        List<PayOrderPO> rows = orderMapper.selectList(query);
        java.util.Map<String, Integer> counts = attemptCountsOf(tenantId, rows);
        List<OrderView> list = rows.stream()
                .map(po -> {
                    OrderView view = toView(po);
                    return new OrderView(view.payNo(), view.outTradeNo(), view.mchNo(), view.appId(),
                            view.scene(), view.amount(), view.fee(), view.paidAmount(),
                            view.channelCode(), view.sourceNo(), view.status(), view.channelStatus(),
                            view.expireAt(), view.paidAt(), view.createdAt(), view.payParams(),
                            view.channelOrderNo(), view.attemptNo(),
                            counts.get(view.outTradeNo() + "|" + view.mchNo()));
                })
                .toList();
        return PageResult.of(list, total, (long) current * size < total);
    }

    /** S05：同租户同商户同单号下的支付单总数（第 N 次支付的总尝试数）。 */
    private Integer attemptCountOf(PayOrderPO po) {
        if (po.outTradeNo == null || po.outTradeNo.isBlank()) {
            return null;
        }
        return attemptCountsOf(po.tenantId, List.of(po))
                .get(po.outTradeNo + "|" + po.mchNo);
    }

    /** S05：按 (out_trade_no|mch_no) 统计本页各行所在业务单号的支付单总数，单次查询避免 N+1。 */
    private java.util.Map<String, Integer> attemptCountsOf(String tenantId, List<PayOrderPO> rows) {
        List<String> keys = rows.stream()
                .map(po -> po.outTradeNo)
                .filter(no -> no != null && !no.isBlank())
                .distinct()
                .toList();
        if (keys.isEmpty()) {
            return java.util.Map.of();
        }
        Query<PayOrderPO> query = new Query<PayOrderPO>()
                .eq("tenant_id", tenantId)
                .in("out_trade_no", keys)
                .select("mch_no", "out_trade_no", "attempt_no");
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        for (PayOrderPO row : orderMapper.selectList(query)) {
            if (row.outTradeNo == null) {
                continue;
            }
            String key = row.outTradeNo + "|" + row.mchNo;
            counts.merge(key, 1, Integer::sum);
        }
        return counts;
    }

    /** 导出用：只读查询，硬上限 10000，避免一次拖垮数据库；行内含 tenant_id。 */
    public List<java.util.Map<String, Object>> exportRows(String tenantId, String status,
                                                          String mchNo, String payNo) {
        Query<PayOrderPO> query = new Query<>();
        if (tenantId != null && !tenantId.isBlank()) query.eq("tenant_id", tenantId);
        if (status != null && !status.isBlank()) query.eq("status", status);
        if (mchNo != null && !mchNo.isBlank()) query.eq("mch_no", mchNo);
        if (payNo != null && !payNo.isBlank()) query.eq("pay_no", payNo);
        query.orderByDesc("id").last("LIMIT 10000");
        return orderMapper.selectList(query).stream().map(po -> {
            java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("pay_no", po.payNo);
            row.put("out_trade_no", po.outTradeNo);
            row.put("tenant_id", po.tenantId);
            row.put("mch_no", po.mchNo);
            row.put("attempt_no", po.attemptNo == null ? 1 : po.attemptNo);
            row.put("amount", po.amount);
            row.put("status", po.status);
            row.put("channel_code", po.channelCode);
            row.put("created_at", po.createdAt);
            return row;
        }).toList();
    }

    /** 关单：必须先查单；只有渠道明确未支付才允许关单，未知/处理中一律不关。 */
    public OrderView close(String tenantId, String payNo) {
        if (tenantId == null || payNo == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        PayOrderPO po = orderMapper.selectOne(new Query<PayOrderPO>()
                .eq("tenant_id", tenantId).eq("pay_no", payNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (!"INIT".equals(po.status) && !"PAYING".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "当前状态不可关单: " + po.status);
        }
        ChannelAdapter adapter;
        try {
            adapter = resolveAdapter(po.channelCode, po.sourceId, po.mchNo, po.tenantId);
        } catch (AdapterNotReadyException e) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY, e.getMessage());
        }
        if (adapter == null || !adapter.ready()) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY);
        }
        ChannelAdapter.QueryResult queryResult = ChannelApiLogContext.run(
                new ChannelApiLogContext.Meta(po.tenantId, po.mchNo, null, po.outTradeNo,
                        null, null, po.sourceId, po.amount, "SYSTEM"),
                () -> adapter.queryWithResult(
                        new ChannelAdapter.QueryCommand(tenantId, payNo, po.channelOrderNo,
                                po.amount)));
        ChannelState queried = queryResult.state();
        if (queried == ChannelState.SUCCESS) {
            // S06：关单查到已支付 → 收敛为成功 + 补记账 + 补通知，不抛"不能关单"
            OrderView[] resultHolder = {toView(po)};
            transactionTemplate.executeWithoutResult(status -> {
                OrderView after = applyChannelState(resultHolder[0],
                        new ChannelAdapter.PayResult(ChannelState.SUCCESS, java.util.Map.of(),
                                queryResult.channelOrderNo(), queryResult.payerAmountFen()),
                        tenantId, queryResult.orderAmountFen(), adapter.simulationMode());
                publishOrderEvent(after, tenantId);
                resultHolder[0] = after;
            });
            return resultHolder[0];
        }
        ChannelState closed;
        if (isMicropayScene(po.scene)) {
            // S13 / S06：付款码先查单；明确未支付 → 关单；支付中（USERPAYING）不允许撤销；
            // 仅"结果不明确"（UNKNOWN）才撤销（撤销 ≠ 退款）。
            if (definitelyUnpaid(queryResult)) {
                closed = adapter.close(new ChannelAdapter.CloseCommand(tenantId, payNo,
                        po.channelOrderNo));
            } else if (queried == ChannelState.PROCESSING) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "付款码支付中（USERPAYING），不允许撤销，请继续查单等待收敛");
            } else {
                closed = reverseMicropay(adapter, po, tenantId);
            }
        } else {
            if (queried != ChannelState.FAILED) {
                // 未知/处理中/查单失败：不得先关后查，转人工或异常池。
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "渠道未确认未支付，禁止关单: " + queried);
            }
            closed = adapter.close(new ChannelAdapter.CloseCommand(tenantId, payNo,
                    po.channelOrderNo));
        }
        if (closed != ChannelState.SUCCESS) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "渠道关单未确认成功: " + closed);
        }
        com.pay.milipay.kernel.state.TransitionDecision decision =
                PaymentStateMachine.transitionTo(
                        com.pay.milipay.trade.domain.statemachine.PaymentState.valueOf(po.status), "CLOSED");
        if (!decision.allowed()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "关单状态流转非法: " + po.status);
        }
        String closedStatus = decision.nextState();
        transactionTemplate.executeWithoutResult(status -> {
            // 渠道查单/关单是外部调用，不能持锁；回到事务内必须重新加行锁复核状态，
            // 否则与回调并发时会把已 SUCCESS 的订单覆盖成 CLOSED（TRD-03）。
            PayOrderPO locked = orderMapper.selectOne(new Query<PayOrderPO>()
                    .eq("tenant_id", tenantId).eq("pay_no", payNo).last("LIMIT 1 FOR UPDATE"));
            if (locked == null) {
                throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
            }
            if (!"INIT".equals(locked.status) && !"PAYING".equals(locked.status)) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "关单时订单状态已变化: " + locked.status);
            }
            recordTrace(locked, closedStatus, null, "CLOSE");
            locked.status = closedStatus;
            locked.closedAt = LocalDateTime.now();
            if (updateOrder(locked) == 0) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "关单并发冲突，请重新查单");
            }
        });
        // §9.5：关单成功后主动释放号源预占，不得仅依赖 Redis TTL。
        // release 由 CapacityReservationApi 保证幂等（未预占返回 0）；失败只告警，不回滚已关单事实。
        releaseCapacityOnClose(po);
        return query(new QueryCommand(tenantId, payNo, null));
    }

    /** 关单释放预占：以支付单的号源与金额为准；未装配/失败只留日志。 */
    private void releaseCapacityOnClose(PayOrderPO po) {
        if (capacityReservationApi == null || po == null || isBlank(po.sourceId)) {
            return;
        }
        try {
            capacityReservationApi.release(po.sourceId, po.amount == null ? 0L : po.amount);
        } catch (RuntimeException e) {
            log.warn("capacity release on close failed payNo={} source={}",
                    po.payNo, po.sourceId, e);
        }
    }

    /** S13：查单结果是否"明确未支付"（可安全关单）。 */
    private static boolean definitelyUnpaid(ChannelAdapter.QueryResult result) {
        if (result.state() == ChannelState.FAILED) {
            return true;
        }
        String raw = result.rawStatus() == null ? ""
                : result.rawStatus().trim().toUpperCase(java.util.Locale.ROOT);
        return "NOTPAY".equals(raw) || "CLOSED".equals(raw) || "REVOKED".equals(raw)
                || "PAYERROR".equals(raw);
    }

    /**
     * S13 / V202：付款码"查单不明确"时调用撤销。
     * 撤销不是退款：只有 7 天内的交易可撤销；支付完成后至少 15 秒再调用。
     */
    private ChannelState reverseMicropay(ChannelAdapter adapter,
                                         com.pay.milipay.trade.repository.model.PayOrderPO po,
                                         String tenantId) {
        if (po.createdAt != null
                && java.time.Duration.between(po.createdAt, LocalDateTime.now()).getSeconds() < 15) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "付款码支付后至少 15 秒才能撤销");
        }
        ChannelState reversed = adapter.reverse(new ChannelAdapter.ReverseCommand(
                tenantId, po.payNo, po.channelOrderNo, po.amount == null ? 0 : po.amount,
                "CLOSE_UNKNOWN"));
        if (reversed == ChannelState.FAILED) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "付款码撤销失败（支付中或已超 7 天），请查单后转人工");
        }
        return reversed;
    }

    /**
     * 超时未终态查单收敛（TRD-06 / 需求 §9.3、§9.6）：扫描超期 INIT/PAYING 单并查渠道，
     * 只有渠道给出明确终态才推进；未知/处理中保持原状，交由下一轮或人工处置。
     * 幂等：重复执行只对状态发生变化的单计数。
     */
    @Override
    public int queryPending(LocalDateTime cutoff) {
        LocalDateTime since = cutoff == null ? LocalDateTime.now().minusMinutes(30) : cutoff;
        List<PayOrderPO> pending = orderMapper.selectList(new Query<PayOrderPO>()
                .in("status", "INIT", "PAYING")
                .lt("created_at", since)
                .orderByAsc("id")
                .last("LIMIT 200"));
        if (queryScheduleService != null) {
            LocalDateTime now = LocalDateTime.now();
            pending = pending.stream()
                    .filter(p -> queryScheduleService.due(p.tenantId, p.payNo, now))
                    .toList();
        }
        int converged = converge(pending);
        if (queryScheduleService != null) {
            LocalDateTime now = LocalDateTime.now();
            for (PayOrderPO po : pending) {
                // S06：查单成功后不再推进梯度，避免终态订单被误判耗尽
                String current = orderMapper.selectStatusByPayNo(po.tenantId, po.payNo);
                if (!"INIT".equals(current) && !"PAYING".equals(current)) {
                    continue;
                }
                // §9.3：跨日差错补单走独立的六阶梯度；当日单走主链路七阶。
                boolean crossDay = po.createdAt != null
                        && po.createdAt.toLocalDate().isBefore(now.toLocalDate());
                boolean exhausted = queryScheduleService.advance(po.tenantId, po.payNo,
                        po.scene, now, crossDay);
                if (exhausted && abnormalPoolService != null) {
                    try {
                        abnormalPoolService.open(po.payNo, po.tenantId, "QUERY_EXHAUSTED", null);
                    } catch (RuntimeException e) {
                        log.warn("open query exhausted pool failed payNo={}", po.payNo, e);
                    }
                }
            }
        }
        return converged;
    }

    /**
     * 未知态查单（T-18 / 需求 §9.3）：只扫 UNKNOWN。UNKNOWN 的钱可能已在渠道侧，
     * 必须逐笔查单收敛；渠道仍给 UNKNOWN/PROCESSING 就保持原状，交下一轮或人工。
     * 不能复用 {@link #queryPending}：它只扫 INIT/PAYING，UNKNOWN 永远扫不到。
     */
    @Override
    public int queryUnknown(LocalDateTime cutoff) {
        LocalDateTime since = cutoff == null ? LocalDateTime.now().minusMinutes(5) : cutoff;
        // M07：UNKNOWN 状态从未被写入（PaymentStateMachine 不产出该持久态），
        // T-18 改为扫超期 PAYING；未知态由渠道查单结果继续留在 PROCESSING。
        List<PayOrderPO> unknown = orderMapper.selectList(new Query<PayOrderPO>()
                .eq("status", "PAYING")
                .lt("created_at", since)
                .orderByAsc("id")
                .last("LIMIT 200"));
        return converge(unknown);
    }

    /**
     * 已过期未终态单：先查单后关单（§9.5，防长款）。查单确认已支付的不关。
     *
     * <p>S06 / T-19 编排：付款码（MICROPAY/BARCODE/SCAN）单走 {@link #close} 内部的
     * 撤销分支（先查单，明确未支付才关单，不明确走 15 秒闸门撤销，撤销 ≠ 退款）；
     * 其余单走普通关单（V3 close）。关单/撤销失败按 pay_no 计数（PAY_CLOSE_FAIL 池单），
     * 累计 ≥ {@value AbnormalPoolService#CLOSE_RETRY_LIMIT} 次后停止自动重试，等人工处置
     * （§9.5"关单失败重试超 3 次仍继续"是绝对禁止项）。</p>
     */
    @Override
    public int closeExpired(LocalDateTime cutoff) {
        LocalDateTime before = cutoff == null ? LocalDateTime.now() : cutoff;
        List<PayOrderPO> expired = orderMapper.selectList(new Query<PayOrderPO>()
                .in("status", "INIT", "PAYING", "UNKNOWN")
                .lt("expire_at", before)
                .orderByAsc("id")
                .last("LIMIT 200"));
        int closed = 0;
        for (PayOrderPO po : expired) {
            if (abnormalPoolService != null
                    && abnormalPoolService.closeRetryExhausted(po.tenantId, po.payNo)) {
                log.info("expired close retry exhausted, skip payNo={}", po.payNo);
                continue;
            }
            try {
                // 付款码与普通单统一走 close：内部已按场景分流（付款码→查单→未付关单/不明确撤销）。
                close(po.tenantId, po.payNo);
                closed++;
            } catch (RuntimeException e) {
                if (isReverseWindowPending(e)) {
                    // 15 秒撤销窗口未到：不算失败、不计数，下一轮再试
                    log.info("expired close pending reverse window payNo={}", po.payNo);
                    continue;
                }
                // 已支付/未确认未支付/渠道异常都不允许关单，计数并留痕；≥3 次入异常池并停止重试
                log.info("expired close skipped payNo={} reason={}", po.payNo, e.getMessage());
                if (abnormalPoolService != null) {
                    int fails = abnormalPoolService.bumpCloseFailure(po.tenantId, po.payNo,
                            e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
                    if (fails >= AbnormalPoolService.CLOSE_RETRY_LIMIT) {
                        log.warn("expired close entered abnormal pool payNo={} fails={}",
                                po.payNo, fails);
                    }
                }
            }
        }
        return closed;
    }

    /** S13：付款码撤销的 15 秒窗口未到（窗口期内不算关单失败，不计数）。 */
    private static boolean isReverseWindowPending(RuntimeException e) {
        return e.getMessage() != null && e.getMessage().contains("至少 15 秒");
    }

    /** 逐笔查单，只有渠道给出明确终态才推进；返回状态发生变化的笔数。 */
    private int converge(List<PayOrderPO> pending) {
        int converged = 0;
        for (PayOrderPO po : pending) {
            ChannelAdapter adapter;
            try {
                adapter = resolveAdapter(po.channelCode, po.sourceId, po.mchNo, po.tenantId);
            } catch (AdapterNotReadyException e) {
                log.warn("pay query adapter not ready payNo={} reason={}", po.payNo, e.getMessage());
                continue;
            }
            if (adapter == null || !adapter.ready()) {
                continue;
            }
            ChannelAdapter.QueryResult queryResult;
            try {
                queryResult = ChannelApiLogContext.run(
                        new ChannelApiLogContext.Meta(po.tenantId, po.mchNo, null, po.outTradeNo,
                                null, null, po.sourceId, po.amount, "JOB"),
                        () -> adapter.queryWithResult(new ChannelAdapter.QueryCommand(
                                po.tenantId, po.payNo, po.channelOrderNo, po.amount)));
            } catch (RuntimeException e) {
                log.warn("pay query failed payNo={}", po.payNo, e);
                continue;
            }
            ChannelState state = queryResult.state();
            if (state == ChannelState.UNKNOWN) {
                // S06：未知态用 channel_status=UNKNOWN 表达，不新增订单状态值（裁决 2）
                if (!"UNKNOWN".equals(po.channelStatus)) {
                    po.channelStatus = "UNKNOWN";
                    updateOrder(po);
                }
                continue;
            }
            if (state == ChannelState.PROCESSING) {
                continue;
            }
            OrderView before = toView(po);
            boolean[] changed = {false};
            OrderView[] afterHolder = {before};
            transactionTemplate.executeWithoutResult(status -> {
                OrderView after = applyChannelState(before,
                        new ChannelAdapter.PayResult(state, java.util.Map.of(),
                                queryResult.channelOrderNo(), queryResult.payerAmountFen()),
                        po.tenantId, queryResult.orderAmountFen(), adapter.simulationMode());
                if (!before.status().equals(after.status())) {
                    publishOrderEvent(after, po.tenantId);
                    changed[0] = true;
                    afterHolder[0] = after;
                }
            });
            if (changed[0]) {
                confirmCapacity(afterHolder[0]);
                converged++;
            }
        }
        return converged;
    }

    private void persistOrder(CreateCommand command, AppCredentialApi.AppSnapshot app,
                              MerchantQueryApi.MerchantSnapshot mch, RouteApi.RouteDecision route,
                              AttributionSnapshotApi.Snapshot attribution, OrderView view,
                              String requestHash, int attemptNo, boolean reattempt) {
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
                order.bizType = normalizeBizType(command.bizType());
                order.bizNo = isBlank(command.bizNo()) ? null : command.bizNo().trim();
                // S05：同一商户订单号可有多张支付单，attempt_no 标识第几次
                order.attemptNo = attemptNo;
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
                // S02：决策日志补可解释三要素（旧字段不动）；route_decision_log 列自 v4 起已存在
                logPo.ruleVersion = route.ruleVersion();
                logPo.weightVersion = route.weightVersion();
                logPo.costSnapshot = route.costBp() == null ? null : route.costBp().longValue();
                logPo.elapsedMs = (int) route.elapsedMs();
                logPo.decidedAt = LocalDateTime.now();
                routeLogMapper.insert(logPo);

                recordIdempotent(app.tenantId(), app.mchNo(), command.outTradeNo(), requestHash,
                        view, attemptNo, reattempt);
            });
        } catch (org.springframework.dao.DuplicateKeyException e) {
            // 并发同键：唯一键兜底，返回已落订单
            log.warn("duplicate order request tenant={} outTradeNo={}", app.tenantId(), command.outTradeNo());
            throw new BizException(CommonErrorCode.PAY_IDEMPOTENT_CONFLICT);
        }
    }

    private ChannelAdapter.PayResult callChannel(ChannelAdapter adapter, CreateCommand command,
                                                 String payNo, String sourceNo, String clientIp) {
        // S13：付款码的 spbill_create_ip 是服务器出口 IP，不能传用户 IP（V201）
        String channelClientIp = isMicropayScene(command.scene()) ? serverEgressIp : clientIp;
        try {
            return adapter.payWithResult(new ChannelAdapter.PayCommand(
                    null, payNo, command.amountFen(), "CNY", command.scene(),
                    sourceNo, callbackNotifyUrl(adapter.channelCode(), sourceNo), null,
                    command.subject(), command.payMode(), command.openId(), command.authCode(),
                    LocalDateTime.now().plusMinutes(30), channelClientIp, null,
                    command.openIdAppId()));
        } catch (AdapterNotReadyException e) {
            log.warn("adapter not ready at pay channel={}", adapter.channelCode());
            return ChannelAdapter.PayResult.of(ChannelState.SYSTEM_ERROR);
        } catch (RuntimeException e) {
            log.error("adapter pay failed channel={}", adapter.channelCode(), e);
            return ChannelAdapter.PayResult.of(ChannelState.UNKNOWN);
        }
    }

    /** S13：付款码场景判定（兼容 BARCODE/SCAN 别名）。 */
    private static boolean isMicropayScene(String scene) {
        if (scene == null) {
            return false;
        }
        String value = scene.trim().toUpperCase(java.util.Locale.ROOT);
        return value.contains("MICRO") || value.contains("BARCODE") || value.contains("SCAN");
    }

    /** M04：平台回调地址 = 基地址 + /v1/callback/{channel}/{sourceNo}；商户传入的 notify_url 一律忽略。 */
    private String callbackNotifyUrl(String channelCode, String sourceNo) {
        if (sourceNo == null || sourceNo.isBlank()) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY,
                    "路由未返回号源，无法生成回调地址");
        }
        String base = callbackBaseUrl == null ? "" : callbackBaseUrl.trim();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/v1/callback/" + channelCode.toLowerCase(java.util.Locale.ROOT)
                + "/" + sourceNo;
    }

    /**
     * P-D1：下单前"商户 ↔ 号源 ↔ 应用标识 ↔ 子商户号"四方一致校验。
     *
     * <p>P1-8（红线 10 残留）：按"实际选中的号源"判定，且不再有静默放行路径——
     * 选中号源有 ACTIVE 台账 → 按台账逐项校验；台账存在但非 ACTIVE（FROZEN/REVOKED 等）
     * → 以台账为准拒绝；台账完全无记录（未迁移存量）→ 显式走存量回退：
     * 用号源凭证快照的 subMchId 校验"非空且 ≠ spMchId"，并告警留痕。</p>
     */
    private void assertMappingConsistent(String tenantId, String mchNo, String channelCode,
                                         String sourceNo, String scene, String openIdAppId,
                                         String sourceOwnerTenantId) {
        if (channelMerchantMappingApi == null) {
            return;
        }
        com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.MappingSnapshot mapping =
                channelMerchantMappingApi.findActive(tenantId, mchNo, channelCode, sourceNo)
                        .orElse(null);
        if (mapping == null) {
            // P1-8：无 ACTIVE 台账时区分"台账存在但被冻结/吊销"与"未迁移存量"，
            // 不允许出现"台账校验跳过 + 静默回落"的组合。
            com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.MappingSnapshot anyStatus =
                    channelMerchantMappingApi.findLatestMapping(tenantId, mchNo, channelCode,
                            sourceNo).orElse(null);
            if (anyStatus != null) {
                throw new BizException(CommonErrorCode.MCH_CHANNEL_NOT_REPORTED,
                        "商户在该号源的渠道报备未完成: " + anyStatus.reportStatus());
            }
            // 未迁移存量（过渡期）：显式回退号源凭证的 subMchId 并校验（红线 10），留痕告警
            if (channelCredentialApi == null) {
                log.warn("mapping legacy fallback without credential api tenant={} mch={} "
                        + "channel={} source={}", tenantId, mchNo, channelCode, sourceNo);
                return;
            }
            com.pay.milipay.contracts.channel.ChannelCredentialApi.CredentialSnapshot snapshot =
                    channelCredentialApi.activeCredential(sourceOwnerTenantId, sourceNo).orElse(null);
            if (snapshot == null) {
                log.warn("mapping legacy fallback without active credential tenant={} mch={} "
                        + "channel={} source={}", tenantId, mchNo, channelCode, sourceNo);
                return;
            }
            String legacySubMchId = snapshot.subMchId();
            if (legacySubMchId == null || legacySubMchId.isBlank()
                    || legacySubMchId.equals(snapshot.spMchId())) {
                throw new BizException(CommonErrorCode.PARAM_INVALID,
                        "子商户号缺失或等于服务商商户号（红线 10）");
            }
            log.warn("mapping legacy fallback: no ledger row, using credential subMchId "
                            + "(masked ****{}) tenant={} mch={} channel={} source={}",
                    tail4(legacySubMchId), tenantId, mchNo, channelCode, sourceNo);
            return;
        }
        if (!"ACTIVE".equalsIgnoreCase(mapping.reportStatus())) {
            throw new BizException(CommonErrorCode.MCH_CHANNEL_NOT_REPORTED,
                    "商户在该号源的渠道报备未完成: " + mapping.reportStatus());
        }
        // F15 阶段 2：支付宝令牌失效只阻断该商户该号源的新交易
        if ("ALIPAY".equalsIgnoreCase(channelCode)) {
            boolean tokenUsable = "VALID".equalsIgnoreCase(mapping.tokenStatus())
                    && (mapping.tokenReExpiresAt() == null
                            || mapping.tokenReExpiresAt().isAfter(LocalDateTime.now()));
            if (!tokenUsable) {
                throw new BizException(CommonErrorCode.MCH_CHANNEL_TOKEN_INVALID);
            }
        }
        if (scene != null && !scene.isBlank() && !mapping.scenes().isEmpty()
                && !mapping.scenes().contains(scene.trim().toUpperCase(java.util.Locale.ROOT))) {
            throw new BizException(CommonErrorCode.CHANNEL_PRODUCT_NOT_OPEN,
                    "该渠道场景未开通: " + scene);
        }
        if (channelCredentialApi == null) {
            return;
        }
        com.pay.milipay.contracts.channel.ChannelCredentialApi.CredentialSnapshot snapshot =
                channelCredentialApi.activeCredential(sourceOwnerTenantId, sourceNo).orElse(null);
        if (snapshot == null) {
            return;
        }
        String channelMerchantId = mapping.channelMerchantId();
        if (channelMerchantId == null || channelMerchantId.isBlank()
                || channelMerchantId.equals(snapshot.spMchId())) {
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "子商户号缺失或等于服务商商户号（红线 10）");
        }
        if (openIdAppId != null && !openIdAppId.isBlank()
                && !openIdAppId.equals(snapshot.spAppId())
                && !openIdAppId.equals(mapping.subAppid())
                && !openIdAppId.equals(snapshot.subAppId())) {
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "appid 与 openid 不匹配：台账 sub_appid 与号源凭证均不匹配");
        }
    }

    /** M08：按号源装配；号源缺失或提供者未装配时回落进程内适配器（单测/本地）。 */
    private ChannelAdapter resolveAdapter(String channelCode, String sourceNo,
                                          String mchNo, String tenantId) {
        if (channelAdapterProvider != null && sourceNo != null && !sourceNo.isBlank()) {
            ChannelAdapter adapter = channelAdapterProvider.resolveBySource(channelCode, sourceNo,
                    mchNo, tenantId);
            if (adapter != null) {
                return adapter;
            }
            return channelAdapterProvider.resolveBySource(channelCode, sourceNo);
        }
        return adapters.get(channelCode);
    }

    /** 号源级适配器解析器；凭证与路径服务可选，未装配时回落进程内适配器。 */
    private SourceAdapterResolver resolver() {
        SourceAdapterResolver resolver = this.sourceAdapterResolver;
        if (resolver == null) {
            resolver = new SourceAdapterResolver(adapterFactory, channelCredentialApi,
                    channelApiConfigApi, channelMerchantMappingApi, adapters);
            resolver.setGateways(wxBaseUrl, alipayGateway, alipaySandboxGateway);
            this.sourceAdapterResolver = resolver;
        }
        return resolver;
    }

    private SourceAdapterResolver sourceAdapterResolver;

    private OrderView applyChannelState(OrderView view, ChannelAdapter.PayResult result,
                                        String tenantId, Long channelOrderAmountFen,
                                        boolean simulation) {
        ChannelState state = result.state();
        PayOrderPO order = orderMapper.selectOne(new Query<PayOrderPO>()
                .eq("tenant_id", tenantId).eq("pay_no", view.payNo()).last("LIMIT 1"));
        if (order == null) {
            return withPayResult(view, result);
        }
        String target = PaymentStateMachine.channelStatus(state);
        com.pay.milipay.kernel.state.TransitionDecision decision =
                PaymentStateMachine.transitionTo(
                        com.pay.milipay.trade.domain.statemachine.PaymentState.valueOf(order.status), target);
        if (!decision.allowed()) {
            // 渠道已给结果但本地状态不允许：不改状态，进异常池等人工处置（S06）
            log.warn("illegal payment transition payNo={} from={} target={}", order.payNo, order.status, target);
            if (abnormalPoolService != null) {
                try {
                    abnormalPoolService.open(order.payNo, order.tenantId, "STATUS_CONFLICT",
                            channelOrderAmountFen);
                } catch (RuntimeException e) {
                    log.warn("open status conflict pool failed payNo={}", order.payNo, e);
                }
            }
            return withPayResult(toView(order), result);
        }
        String next = decision.nextState();
        // S05：查单/关单收敛路径也要识别"同一业务单已有成功尝试"的双扣场景，
        // 与回调路径口径一致：照常入账（置 SUCCESS），但必须进异常池并发出 payment.duplicate_paid。
        boolean duplicatePaid = false;
        if ("SUCCESS".equals(next) && !"SUCCESS".equals(order.status)) {
            long otherSuccess = orderMapper.countSuccessByOutTradeNo(
                    order.tenantId, order.outTradeNo);
            boolean staleAttempt = findIdempotent(order.tenantId, order.mchNo, order.idempotencyKey)
                    .map(record -> record.latestPayNo != null
                            && !record.latestPayNo.equals(order.payNo))
                    .orElse(false);
            duplicatePaid = otherSuccess > 0 || staleAttempt;
        }
        // F03：同步/查单/回调三路径统一金额口径。成功前先比对渠道订单金额：
        // 金额不一致不改状态、进异常池；渠道未回传金额（非仿真）只记日志等回调，不误判为金额不符。
        if ("SUCCESS".equals(next)) {
            if (channelOrderAmountFen == null && !simulation) {
                log.info("channel order amount missing; wait callback payNo={} state={}",
                        order.payNo, state);
                return withPayResult(toView(order), result);
            }
            if (channelOrderAmountFen != null && !channelOrderAmountFen.equals(order.amount)) {
                openAmountMismatch(order, channelOrderAmountFen);
                return withPayResult(toView(order), result);
            }
        }
        recordTrace(order, next, state.name(), "CHANNEL");
        order.status = next;
        order.channelStatus = state.name();
        if (result.channelOrderNo() != null && !result.channelOrderNo().isBlank()) {
            order.channelOrderNo = result.channelOrderNo();
        }
        if ("SUCCESS".equals(next)) {
            order.paidAt = LocalDateTime.now();
            // 实付金额以渠道回传为准；渠道未回传时按订单金额（仿真/已校验一致）
            order.paidAmount = result.paidAmountFen() != null
                    ? result.paidAmountFen() : order.amount;
        }
        updateOrder(order);
        OrderView updated = withPayResult(toView(order), result);
        if ("SUCCESS".equals(next)) {
            // P1-13：成功收敛点把成功视图定格进幂等记录——同步受理 / 查单收敛 / 关单查到已支付
            // 共用本路径；商户重放返回首次成功结果而不是渠道调用前的请求快照（INIT 视图）。
            updateIdempotentResponse(order.tenantId, order.mchNo, order.idempotencyKey, updated);
        }
        if (duplicatePaid) {
            flagDuplicatePaid(order, order.paidAmount == null ? order.amount : order.paidAmount);
        }
        return updated;
    }

    /** F03：金额不一致/缺失进异常池，订单状态保持不变。 */
    private void openAmountMismatch(PayOrderPO order, Long channelAmountFen) {
        log.warn("channel amount mismatch payNo={} orderAmount={} channelAmount={}",
                order.payNo, order.amount, channelAmountFen);
        if (abnormalPoolService == null) {
            return;
        }
        try {
            abnormalPoolService.open(order.payNo, order.tenantId, "AMOUNT_MISMATCH",
                    channelAmountFen);
        } catch (RuntimeException e) {
            log.warn("open amount mismatch pool failed payNo={}", order.payNo, e);
        }
    }

    /** 渠道调起参数只随本次响应/幂等快照返回，不落订单表，避免二维码与预支付参数长期存库。 */
    private OrderView withPayResult(OrderView view, ChannelAdapter.PayResult result) {
        String channelOrderNo = result.channelOrderNo() == null
                ? view.channelOrderNo() : result.channelOrderNo();
        return new OrderView(view.payNo(), view.outTradeNo(), view.mchNo(), view.appId(),
                view.scene(), view.amount(), view.fee(), view.paidAmount(), view.channelCode(),
                view.sourceNo(), view.status(), view.channelStatus(), view.expireAt(),
                view.paidAt(), view.createdAt(), result.payParams(), channelOrderNo,
                view.attemptNo(), view.attemptCount());
    }

    /** S05：查单/关单收敛发现双扣——进异常池并发布 payment.duplicate_paid（不自动退款）。 */
    private void flagDuplicatePaid(PayOrderPO order, long amountFen) {
        log.warn("duplicate paid detected on converge payNo={} outTradeNo={} amount={}",
                order.payNo, order.outTradeNo, amountFen);
        if (abnormalPoolService != null) {
            try {
                abnormalPoolService.open(order.payNo, order.tenantId, "DUPLICATE_PAID", amountFen);
            } catch (RuntimeException e) {
                log.warn("open duplicate paid pool failed payNo={}", order.payNo, e);
            }
        }
        NotifyApi api = notifyApiProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        try {
            api.publish(new NotifyApi.NotifyEvent(order.tenantId, "PAY_ORDER", order.payNo,
                    "payment.duplicate_paid", PaymentEventPayloads.of(order.payNo, order.tenantId,
                    order.mchNo, "SUCCESS", amountFen,
                    order.fee == null ? 0L : order.fee, order.channelCode, order.paidAt)));
        } catch (RuntimeException e) {
            log.warn("duplicate paid notify failed payNo={}", order.payNo, e);
        }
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
            long paidAmount = view.paidAmount() == null ? view.amount() : view.paidAmount();
            api.publish(new NotifyApi.NotifyEvent(tenantId, "PAY_ORDER", view.payNo(), eventType,
                    PaymentEventPayloads.of(view.payNo(), tenantId, view.mchNo(), view.status(),
                            paidAmount, view.fee(), view.channelCode(), view.paidAt())));
        } catch (RuntimeException e) {
            log.warn("notify publish failed payNo={}", view.payNo());
        }
    }

    private void recordTrace(PayOrderPO order, String to, String channelStatus, String source) {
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

    /**
     * 查幂等记录（§9.2：幂等键 = tenant + mch_no + out_trade_no）。
     *
     * <p>mch_no 参与查询是为了隔离"同服务商下不同商户共用单号"；
     * 历史数据 mch_no 为 '' 的退款/分账记录不含商户维度，用精确空串查询不会误命中支付单。</p>
     */
    private Optional<IdempotencyRecordPO> findIdempotent(String tenantId, String mchNo, String key) {
        return Optional.ofNullable(idempotencyMapper.selectOne(new Query<IdempotencyRecordPO>()
                .eq("tenant_id", tenantId)
                .eq("mch_no", mchNo == null ? "" : mchNo)
                .eq("idempotency_key", key)
                .last("LIMIT 1")));
    }

    /**
     * 落首次幂等快照（§9.1 #5）。
     *
     * <p>{@code request_snapshot_json} 写入后永不修改（首次请求快照，P1-13 保留该语义）；
     * {@code response_json} 是最新响应快照——成功收敛点（applyChannelState/回调收敛）写入的
     * SUCCESS 视图会定格，重放命中已成功单时返回它（P1-13）。两者语义分离。</p>
     */
    private void recordIdempotent(String tenantId, String mchNo, String key, String requestHash,
                                  OrderView view, int attemptNo, boolean reattempt) {
        if (reattempt) {
            IdempotencyRecordPO existing = idempotencyMapper.selectOne(new Query<IdempotencyRecordPO>()
                    .eq("tenant_id", tenantId)
                    .eq("mch_no", mchNo == null ? "" : mchNo)
                    .eq("idempotency_key", key)
                    .last("LIMIT 1"));
            if (existing != null) {
                existing.attemptNo = attemptNo;
                existing.latestPayNo = view.payNo();
                existing.responseStatus = view.status();
                existing.responseJson = writeJson(view);
                // P1-12 双保险：携带 attempt 条件更新，抢占的 attempt 已被并发推进时拒绝落新单
                if (updateIdempotent(idempotencyMapper, existing, attemptNo) == 0) {
                    throw new BizException(CommonErrorCode.PAY_IDEMPOTENT_CONFLICT,
                            "重付并发冲突，请重试");
                }
                return;
            }
        }
        try {
            IdempotencyRecordPO po = new IdempotencyRecordPO();
            po.tenantId = tenantId;
            po.mchNo = mchNo == null ? "" : mchNo;
            po.idempotencyKey = key;
            po.bizType = "PAY";
            po.requestHash = requestHash;
            po.responseStatus = view.status();
            po.requestSnapshotJson = writeJson(view);
            po.responseJson = po.requestSnapshotJson;
            po.expireAt = LocalDateTime.now().plusHours(24);
            po.hitCount = 0;
            po.attemptNo = attemptNo;
            po.latestPayNo = view.payNo();
            idempotencyMapper.insert(po);
        } catch (org.springframework.dao.DuplicateKeyException ignore) {
            // 并发落库由唯一键兜底
        }
    }

    /**
     * 渠道回写：只更新"最新快照"，首次请求快照保持不变。
     * P1-13：static 包内可见，回调收敛（TradeCallbackServiceImpl）成功时复用同一入口，
     * 保证三条收敛路径（同步受理 / 查单 / 回调）的成功视图都进幂等记录。
     */
    static void updateIdempotentResponse(IdempotencyRecordRepository idempotencyMapper,
                                         ObjectMapper objectMapper,
                                         String tenantId, String mchNo, String key,
                                         OrderView view) {
        if (idempotencyMapper == null || objectMapper == null
                || key == null || key.isBlank()) {
            return;
        }
        IdempotencyRecordPO po = idempotencyMapper.selectOne(new Query<IdempotencyRecordPO>()
                .eq("tenant_id", tenantId)
                .eq("mch_no", mchNo == null ? "" : mchNo)
                .eq("idempotency_key", key)
                .last("LIMIT 1"));
        if (po != null) {
            po.responseStatus = view.status();
            po.responseJson = writeJson(objectMapper, view);
            // S05：只让"当前最新尝试"更新 latest_pay_no，旧单迟到回调不能覆盖
            if (po.latestPayNo == null || po.latestPayNo.equals(view.payNo())) {
                po.latestPayNo = view.payNo();
            }
            updateIdempotent(idempotencyMapper, po, null);
        }
    }

    private void updateIdempotentResponse(String tenantId, String mchNo, String key,
                                          OrderView view) {
        updateIdempotentResponse(idempotencyMapper, objectMapper, tenantId, mchNo, key, view);
    }

    /**
     * 重放时返回哪个快照（P1-13）。
     *
     * <p>命中已成功单：返回成功收敛时的响应快照（首次成功视图，含金额/渠道单号/状态 SUCCESS），
     * 不再返回渠道调用前的 {@code request_snapshot_json}（INIT 视图）。</p>
     *
     * <p>终态失败/关闭（无成功视图）：沿用首次请求快照口径；非终态（INIT/PROCESSING/UNKNOWN）
     * 返回最新快照，让商户看到仍在处理，而不是把"处理中"当成最终结果。</p>
     */
    private OrderView replayView(IdempotencyRecordPO record, String tenantId, String outTradeNo) {
        String first = record.requestSnapshotJson;
        String latest = record.responseJson;
        if ("SUCCESS".equalsIgnoreCase(record.responseStatus) && !isBlank(latest)) {
            return readView(latest, tenantId, record.mchNo, outTradeNo);
        }
        boolean terminal = isTerminalStatus(record.responseStatus);
        String chosen = terminal && first != null && !first.isBlank() ? first : latest;
        return readView(chosen, tenantId, record.mchNo, outTradeNo);
    }

    private static boolean isTerminalStatus(String status) {
        return "SUCCESS".equalsIgnoreCase(status) || "FAILED".equalsIgnoreCase(status)
                || "CLOSED".equalsIgnoreCase(status);
    }

    private void bumpHit(IdempotencyRecordPO po) {
        po.hitCount = (po.hitCount == null ? 0 : po.hitCount) + 1;
        updateIdempotent(po);
    }

    private int updateOrder(PayOrderPO po) {
        return orderMapper.update(po, new Update<PayOrderPO>()
                .eq("id", po.id).eq("tenant_id", po.tenantId));
    }

    private int updateIdempotent(IdempotencyRecordPO po) {
        return idempotencyMapper.update(po, new Update<IdempotencyRecordPO>()
                .eq("id", po.id).eq("tenant_id", po.tenantId));
    }

    /** P1-12：attempt 条件更新；expectedAttemptNo 非空时仅当 attempt_no 未被并发推进才生效。 */
    private static int updateIdempotent(IdempotencyRecordRepository idempotencyMapper,
                                        IdempotencyRecordPO po, Integer expectedAttemptNo) {
        Update<IdempotencyRecordPO> condition = new Update<IdempotencyRecordPO>()
                .eq("id", po.id).eq("tenant_id", po.tenantId);
        if (expectedAttemptNo != null) {
            condition = condition.eq("attempt_no", expectedAttemptNo);
        }
        return idempotencyMapper.update(po, condition);
    }

    /**
     * S05 防串单：按租户 + 商户 + 商户单号取最新一张支付单。
     * {@code mch_no} 谓词隔离"同服务商下不同商户共用单号"；调用方无商户维度时传 null
     * （保持租户级查询，如开放 API 按单号查询）。
     */
    private PayOrderPO findOrder(String tenantId, String mchNo, String outTradeNo) {
        // S05：按业务单取"有效单"——已成功优先，其次最新尝试（不能只按 id 倒序）。
        PayOrderPO effective = orderMapper.selectEffectiveByTenantMchOutTradeNo(
                tenantId, mchNo, outTradeNo);
        if (effective != null) {
            return effective;
        }
        // 兼容旧仓储实现/单测桩：未实现新查询时回落到按 id 取最新一张。
        Query<PayOrderPO> query = new Query<PayOrderPO>()
                .eq("tenant_id", tenantId).eq("out_trade_no", outTradeNo);
        if (mchNo != null && !mchNo.isBlank()) {
            query.eq("mch_no", mchNo);
        }
        return orderMapper.selectOne(query.orderByDesc("id").last("LIMIT 1"));
    }

    private OrderView readView(String json, String tenantId, String mchNo, String outTradeNo) {
        try {
            return objectMapper.readValue(json, OrderView.class);
        } catch (Exception e) {
            PayOrderPO order = findOrder(tenantId, mchNo, outTradeNo);
            if (order == null) {
                throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
            }
            return toView(order);
        }
    }

    private OrderView toView(PayOrderPO po) {
        return new OrderView(po.payNo, po.outTradeNo, po.mchNo, po.appId, po.scene,
                po.amount, po.fee == null ? 0 : po.fee, po.paidAmount, po.channelCode, po.sourceId,
                po.status, po.channelStatus, po.expireAt, po.paidAt, po.createdAt,
                java.util.Map.of(), po.channelOrderNo, po.attemptNo, null);
    }

    private long calculateFee(long amount, AttributionSnapshotApi.Snapshot attribution) {
        if (attribution.rateBp() <= 0) {
            return 0;
        }
        return FeeCalculator.calculate(new FeeCalculator.FeeRequest(amount, attribution.rateBp(),
                null, attribution.capFeeFen(), Rounding.HALF_UP)).feeFen();
    }

    /** 幂等请求哈希：同键异参判定依据；包级可见以便测试复用同一口径。M04：notify_url 由平台生成，不参与哈希。 */
    public static String requestHash(CreateCommand command) {
        return sha256(String.join("|", command.appId(), command.outTradeNo(),
                Long.toString(command.amountFen()), command.scene(), command.channelCode(),
                command.subject() == null ? "" : command.subject()));
    }

    /** §8.3 四分因映射：路由聚合 reason → 分立错误码；未知/其他原因（ALL_WEIGHT_ZERO、NO_CANDIDATE、COST_INVALID 等）仍按 NO_ROUTE。 */
    private static CommonErrorCode routeErrorCode(String noRouteReason) {
        if (noRouteReason == null) {
            return CommonErrorCode.NO_ROUTE;
        }
        return switch (noRouteReason) {
            case "ALL_CHANNEL_UNAVAILABLE" -> CommonErrorCode.ROUTE_ALL_CHANNEL_UNAVAILABLE;
            case "ALL_QUOTA_EXHAUSTED" -> CommonErrorCode.ROUTE_ALL_QUOTA_EXHAUSTED;
            case "ALL_SCENE_NOT_OPEN" -> CommonErrorCode.ROUTE_ALL_SCENE_NOT_OPEN;
            case "CHANNEL_MAINTAIN" -> CommonErrorCode.ROUTE_CHANNEL_MAINTAIN;
            case "MCH_NOT_BOUND" -> CommonErrorCode.MCH_NOT_BOUND;
            default -> CommonErrorCode.NO_ROUTE;
        };
    }

    /** §9.1 #6：平台单笔上限（金额>0 已在 validate；整数分由 long 类型保证）。 */
    /**
     * §6.9 限制新增：只冻结新交易入口（MERCHANT / APP 在前，SOURCE 在路由选中后按具体号源校验）。
     * 未装配查询契约时不影响既有交易；限制只拦新增，查询/退款/对账不受影响。
     */
    private void assertNotRestricted(AppCredentialApi.AppSnapshot app, String sourceNo) {
        com.pay.milipay.contracts.merchant.MerchantRestrictionQueryApi api =
                restrictionProvider == null ? null : restrictionProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        boolean restricted = api.restricted(app.tenantId(), app.mchNo(), "MERCHANT",
                app.mchNo())
                || api.restricted(app.tenantId(), app.mchNo(), "APP", app.appId());
        if (!restricted && sourceNo != null && !sourceNo.isBlank()) {
            restricted = api.restricted(app.tenantId(), app.mchNo(), "SOURCE", sourceNo);
        }
        if (restricted) {
            throw new BizException(CommonErrorCode.MERCHANT_RESTRICTED,
                    "商户被限制新增交易（风险处置生效中），查询/退款/对账不受影响");
        }
    }

    private void assertPlatformSingleLimit(long amountFen) {
        com.pay.milipay.contracts.govern.GovernApi govern = governApiProvider == null
                ? null : governApiProvider.getIfAvailable();
        if (govern == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "平台单笔上限配置服务不可用");
        }
        java.util.OptionalLong platformSingle = govern.platformSingleLimitFen();
        if (platformSingle.isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "平台单笔上限未配置，禁止下单");
        }
        if (amountFen > platformSingle.getAsLong()) {
            throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED, "超过平台单笔上限");
        }
    }

    /**
     * §9.1 #11：监管层 + 商户层限额（取严）；平台单笔上限已前置（§9.1 #6），
     * 渠道层限额在路由之后（{@link #assertChannelLimit}）。
     * 日/月累计统计包含 PAYING（已受理未终态），避免少算。
     */
    private void assertPreRouteLimits(String tenantId, String mchNo, long amountFen) {
        com.pay.milipay.contracts.limit.LimitPolicyApi limitApi = limitPolicyApiProvider == null
                ? null : limitPolicyApiProvider.getIfAvailable();
        if (limitApi != null) {
            limitApi.regulatorLimits().ifPresent(l -> assertLayerLimits("监管", l, tenantId,
                    mchNo, null, amountFen));
        }
        merchantQueryApi.limits(tenantId, mchNo).ifPresent(l -> {
            if (l.singleLimit() != null && amountFen > l.singleLimit()) {
                // B-D-21：商户限额与平台单笔上限分立错误码，商户处置动作不同
                throw new BizException(CommonErrorCode.MCH_LIMIT_EXCEEDED, "超过商户单笔限额");
            }
            assertDailyMonthly("商户", l.dailyLimit(), l.monthlyLimit(), tenantId, mchNo,
                    null, amountFen);
        });
    }

    /** 路由后限额：渠道层单笔/日/月。 */
    private void assertChannelLimit(String channelCode, long amountFen, String tenantId,
                                    String mchNo) {
        com.pay.milipay.contracts.limit.LimitPolicyApi limitApi = limitPolicyApiProvider == null
                ? null : limitPolicyApiProvider.getIfAvailable();
        if (limitApi == null) {
            return;
        }
        limitApi.channelLimits(channelCode).ifPresent(l -> assertLayerLimits("渠道",
                new com.pay.milipay.contracts.limit.LimitPolicyApi.Limits(l.singleLimit(),
                        l.dailyLimit(), l.monthlyLimit()), tenantId, mchNo, channelCode, amountFen));
    }

    private void assertLayerLimits(String layer, com.pay.milipay.contracts.limit.LimitPolicyApi.Limits l,
                                   String tenantId, String mchNo, String channelCode, long amountFen) {
        if (l.singleLimit() != null && amountFen > l.singleLimit()) {
            throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED, "超过" + layer + "单笔限额");
        }
        assertDailyMonthly(layer, l.dailyLimit(), l.monthlyLimit(), tenantId, mchNo,
                channelCode, amountFen);
    }

    private void assertDailyMonthly(String layer, Long dailyLimit, Long monthlyLimit,
                                    String tenantId, String mchNo, String channelCode,
                                    long amountFen) {
        // B-D-21：商户层限额用 MCH_LIMIT_EXCEEDED，监管/渠道层保持 AMOUNT_EXCEEDED
        CommonErrorCode limitCode = "商户".equals(layer)
                ? CommonErrorCode.MCH_LIMIT_EXCEEDED : CommonErrorCode.AMOUNT_EXCEEDED;
        if (dailyLimit != null) {
            long used = usedAmount(tenantId, mchNo,
                    LocalDateTime.now().toLocalDate().atStartOfDay(), channelCode);
            if (used + amountFen > dailyLimit) {
                throw new BizException(limitCode, "超过" + layer + "日限额");
            }
        }
        if (monthlyLimit != null) {
            LocalDateTime monthStart = LocalDateTime.now().withDayOfMonth(1)
                    .toLocalDate().atStartOfDay();
            long used = usedAmount(tenantId, mchNo, monthStart, channelCode);
            if (used + amountFen > monthlyLimit) {
                throw new BizException(limitCode, "超过" + layer + "月限额");
            }
        }
    }

    private long usedAmount(String tenantId, String mchNo, LocalDateTime since,
                            String channelCode) {
        Query<PayOrderPO> query = new Query<PayOrderPO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                .ge("created_at", since)
                .in("status", "SUCCESS", "PROCESSING", "PARTIAL_REFUNDED", "PAYING");
        if (channelCode != null && !channelCode.isBlank()) {
            query.eq("channel_code", channelCode);
        }
        return orderMapper.selectList(query)
                .stream().mapToLong(o -> o.amount == null ? 0 : o.amount).sum();
    }

    private void validate(CreateCommand command) {
        if (command == null || isBlank(command.appId()) || isBlank(command.outTradeNo())
                || isBlank(command.channelCode()) || isBlank(command.scene())
                || command.amountFen() <= 0) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
    }

    /**
     * §9 拆单/合单前置校验。
     *
     * <ul>
     *   <li>拆单：一个业务单对应多张支付单，必须给业务组号 biz_no；</li>
     *   <li>合单：仅直连允许，且四个前置（直连形态、合单开关、参与方授权、结算账户）
     *       必须由调用方显式确认；平台不替调用方猜测能力是否开通。</li>
     * </ul>
     */
    private static void validateBizType(CreateCommand command) {
        String bizType = normalizeBizType(command.bizType());
        if (!java.util.Set.of("PAY", "SPLIT", "MERGE").contains(bizType)) {
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "biz_type 只允许 PAY / SPLIT / MERGE");
        }
        if ("PAY".equals(bizType)) {
            return;
        }
        if (isBlank(command.bizNo())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    bizType + " 必须提供业务组号 biz_no");
        }
        if ("MERGE".equals(bizType)) {
            if (!"DIRECT".equalsIgnoreCase(command.payMode())) {
                throw new BizException(CommonErrorCode.CAPABILITY_NOT_ENABLED,
                        "合单仅直连形态允许，当前 pay_mode 非 DIRECT");
            }
            if (!command.mergeCapabilityConfirmed()) {
                throw new BizException(CommonErrorCode.CAPABILITY_NOT_ENABLED,
                        "合单能力未开通：需直连且四个前置（直连形态/合单开关/参与方授权/结算账户）全部满足");
            }
        }
    }

    private static String normalizeBizType(String bizType) {
        return isBlank(bizType) ? "PAY" : bizType.trim().toUpperCase(java.util.Locale.ROOT);
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("json encode failed", e);
        }
    }

    private static String writeJson(ObjectMapper mapper, Object value) {
        try {
            return mapper.writeValueAsString(value);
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

    /** 子商户号脱敏：仅保留末 4 位（对齐台账服务的 lastFourChars 口径），日志不得出现完整子商户号。 */
    private static String tail4(String value) {
        if (value == null) {
            return "null";
        }
        return value.length() <= 4 ? value : value.substring(value.length() - 4);
    }

    private boolean reserveCapacity(String sourceNo, long amountFen) {
        if (capacityReservationApi == null || isBlank(sourceNo)) {
            return false;
        }
        boolean reserved = capacityReservationApi.reserve(sourceNo, amountFen, 1800);
        if (!reserved) {
            throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED, "号源额度不足");
        }
        return true;
    }

    private void releaseCapacity(boolean reserved, String sourceNo, long amountFen) {
        if (reserved && capacityReservationApi != null) {
            capacityReservationApi.release(sourceNo, amountFen);
        }
    }
}
