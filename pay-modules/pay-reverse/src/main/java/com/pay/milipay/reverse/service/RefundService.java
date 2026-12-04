package com.pay.milipay.reverse.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.contracts.notify.NotifyApi;
import com.pay.milipay.kernel.channel.ChannelState;
import com.pay.milipay.reverse.entity.IdempotencyRecordPO;
import com.pay.milipay.reverse.entity.RefundOrderPO;
import com.pay.milipay.reverse.entity.RefundOrderTracePO;
import com.pay.milipay.reverse.mapper.RefundIdempotencyMapper;
import com.pay.milipay.reverse.mapper.RefundOrderMapper;
import com.pay.milipay.reverse.mapper.RefundOrderTraceMapper;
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
 * 退款申请与状态推进（P2-08 核心）。
 *
 * <p>可退基数 = 支付金额 − 已成功退款 − 处理中/已冻结退款；申请即占用额度，未知态保持
 * PROCESSING 不丢冻结。真实渠道退款需凭据，simulation 只返回 PROCESSING，不伪造成功。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.reverse", name = "enabled", havingValue = "true")
public class RefundService {

    private static final Logger log = LoggerFactory.getLogger(RefundService.class);
    private static final List<String> OCCUPIED_STATUS =
            List.of("APPLIED", "APPROVING", "PROCESSING", "SUCCESS");

    private final RefundOrderMapper refundMapper;
    private final RefundOrderTraceMapper traceMapper;
    private final RefundIdempotencyMapper idempotencyMapper;
    private final TradeQueryApi tradeQueryApi;
    private final Map<String, ChannelAdapter> adapters;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;
    private final org.springframework.beans.factory.ObjectProvider<NotifyApi> notifyApiProvider;

    public RefundService(RefundOrderMapper refundMapper, RefundOrderTraceMapper traceMapper,
                         RefundIdempotencyMapper idempotencyMapper, TradeQueryApi tradeQueryApi,
                         List<ChannelAdapter> adapterList, TransactionTemplate transactionTemplate,
                         ObjectMapper objectMapper,
                         org.springframework.beans.factory.ObjectProvider<NotifyApi> notifyApiProvider) {
        this.refundMapper = refundMapper;
        this.traceMapper = traceMapper;
        this.idempotencyMapper = idempotencyMapper;
        this.tradeQueryApi = tradeQueryApi;
        Map<String, ChannelAdapter> map = new LinkedHashMap<>();
        adapterList.forEach(a -> map.put(a.channelCode(), a));
        this.adapters = Map.copyOf(map);
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
        this.notifyApiProvider = notifyApiProvider;
    }

    public record ApplyCommand(String tenantId, String payNo, String outRefundNo, long amount,
                               String reasonCode, String appliedBy, String channelCode) {
    }

    public record RefundView(String refundNo, String outRefundNo, String payNo, long amount,
                             long refundableBefore, Long refundableAfter, String status,
                             String channelRefundNo) {
    }

    public RefundView apply(ApplyCommand command) {
        validate(command);
        TradeQueryApi.PaySnapshot pay = tradeQueryApi.find(command.tenantId(), command.payNo())
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "原单不存在"));
        if (!"SUCCESS".equals(pay.status()) && !"PARTIAL_REFUNDED".equals(pay.status())) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "原单未支付成功，不能退款");
        }
        String requestHash = requestHash(command);
        Optional<IdempotencyRecordPO> idem = findIdem(command.tenantId(), command.outRefundNo());
        if (idem.isPresent()) {
            if (!idem.get().requestHash.equals(requestHash)) {
                throw new BizException(CommonErrorCode.PAY_IDEMPOTENT_CONFLICT);
            }
            bump(idem.get());
            return readView(idem.get(), command);
        }
        long occupied = occupiedAmount(pay.payNo());
        long base = pay.amount() - occupied;
        if (command.amount() <= 0 || command.amount() > base) {
            throw new BizException(CommonErrorCode.REFUND_EXCEED,
                    "可退 " + base + " 分，申请 " + command.amount() + " 分");
        }
        ChannelAdapter adapter = adapters.get(pay.channelCode());
        if (adapter == null || !adapter.ready()) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY,
                    "渠道退款未配置: " + pay.channelCode());
        }

        String refundNo = "RF" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        RefundView initial = new RefundView(refundNo, command.outRefundNo(), command.payNo(),
                command.amount(), base, base - command.amount(), "PROCESSING", null);
        persist(command, initial, requestHash);
        ChannelState state = callChannel(adapter, command, refundNo);
        RefundView result = applyChannelState(initial, state, pay);
        updateIdem(command.tenantId(), command.outRefundNo(), result);
        publishRefundEvent(result, command.tenantId());
        return result;
    }

    public RefundView query(String tenantId, String refundNo, String outRefundNo) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        RefundOrderPO po = refundNo != null
                ? refundMapper.selectOne(new QueryWrapper<RefundOrderPO>()
                .eq("tenant_id", tenantId).eq("refund_no", refundNo).last("LIMIT 1"))
                : refundMapper.selectOne(new QueryWrapper<RefundOrderPO>()
                .eq("tenant_id", tenantId).eq("out_refund_no", outRefundNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return toView(po);
    }

    private void publishRefundEvent(RefundView view, String tenantId) {
        NotifyApi api = notifyApiProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        String eventType = "SUCCESS".equals(view.status()) ? "refund.success"
                : "FAILED".equals(view.status()) ? "refund.failed" : "refund.processing";
        try {
            api.publish(new NotifyApi.NotifyEvent(tenantId, "REFUND", view.refundNo(), eventType,
                    writeJson(view)));
        } catch (RuntimeException e) {
            log.warn("notify publish failed refundNo={}", view.refundNo());
        }
    }

    private void persist(ApplyCommand command, RefundView view, String requestHash) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                RefundOrderPO po = new RefundOrderPO();
                po.refundNo = view.refundNo();
                po.outRefundNo = command.outRefundNo();
                po.payNo = command.payNo();
                po.tenantId = command.tenantId();
                po.amount = command.amount();
                po.refundableBefore = view.refundableBefore();
                po.refundableAfter = view.refundableAfter();
                po.reasonCode = command.reasonCode();
                po.status = "PROCESSING";
                po.appliedBy = command.appliedBy() == null ? "SYSTEM" : command.appliedBy();
                refundMapper.insert(po);

                RefundOrderTracePO trace = new RefundOrderTracePO();
                trace.refundNo = view.refundNo();
                trace.tenantId = command.tenantId();
                trace.fromStatus = "";
                trace.toStatus = "PROCESSING";
                trace.source = "SYSTEM";
                trace.reasonCode = command.reasonCode();
                trace.occurredAt = LocalDateTime.now();
                traceMapper.insert(trace);

                IdempotencyRecordPO idem = new IdempotencyRecordPO();
                idem.tenantId = command.tenantId();
                idem.idempotencyKey = command.outRefundNo();
                idem.bizType = "REFUND";
                idem.requestHash = requestHash;
                idem.responseStatus = view.status();
                idem.responseJson = writeJson(view);
                idem.expireAt = LocalDateTime.now().plusHours(24);
                idem.hitCount = 0;
                idempotencyMapper.insert(idem);
            });
        } catch (org.springframework.dao.DuplicateKeyException e) {
            log.warn("duplicate refund request tenant={} outRefundNo={}", command.tenantId(),
                    command.outRefundNo());
            throw new BizException(CommonErrorCode.PAY_IDEMPOTENT_CONFLICT);
        }
    }

    private ChannelState callChannel(ChannelAdapter adapter, ApplyCommand command, String refundNo) {
        try {
            return adapter.refund(new ChannelAdapter.RefundCommand(command.tenantId(), refundNo,
                    command.payNo(), command.amount(), command.amount(), command.reasonCode()));
        } catch (AdapterNotReadyException e) {
            return ChannelState.SYSTEM_ERROR;
        } catch (RuntimeException e) {
            log.error("refund adapter failed channel={}", adapter.channelCode(), e);
            return ChannelState.UNKNOWN;
        }
    }

    private RefundView applyChannelState(RefundView view, ChannelState state, TradeQueryApi.PaySnapshot pay) {
        RefundOrderPO po = refundMapper.selectOne(new QueryWrapper<RefundOrderPO>()
                .eq("refund_no", view.refundNo()).last("LIMIT 1"));
        if (po == null) {
            return view;
        }
        String next = state == ChannelState.SUCCESS ? "SUCCESS"
                : state == ChannelState.FAILED ? "FAILED" : "PROCESSING";
        RefundOrderTracePO trace = new RefundOrderTracePO();
        trace.refundNo = po.refundNo;
        trace.tenantId = po.tenantId;
        trace.fromStatus = po.status;
        trace.toStatus = next;
        trace.source = "CHANNEL";
        trace.occurredAt = LocalDateTime.now();
        traceMapper.insert(trace);
        po.status = next;
        if ("SUCCESS".equals(next)) {
            po.finishedAt = LocalDateTime.now();
            po.refundableAfter = (po.refundableAfter == null ? 0 : po.refundableAfter);
            boolean full = occupiedAmount(pay.payNo()) >= pay.amount();
            tradeQueryApi.markRefunded(po.tenantId, po.payNo, full);
        }
        refundMapper.updateById(po);
        return toView(po);
    }

    private long occupiedAmount(String payNo) {
        List<RefundOrderPO> rows = refundMapper.selectList(new QueryWrapper<RefundOrderPO>()
                .eq("pay_no", payNo).in("status", OCCUPIED_STATUS));
        return rows.stream().mapToLong(r -> r.amount == null ? 0 : r.amount).sum();
    }

    private Optional<IdempotencyRecordPO> findIdem(String tenantId, String key) {
        return Optional.ofNullable(idempotencyMapper.selectOne(new QueryWrapper<IdempotencyRecordPO>()
                .eq("tenant_id", tenantId).eq("idempotency_key", key).last("LIMIT 1")));
    }

    private void bump(IdempotencyRecordPO po) {
        po.hitCount = (po.hitCount == null ? 0 : po.hitCount) + 1;
        idempotencyMapper.updateById(po);
    }

    private void updateIdem(String tenantId, String key, RefundView view) {
        IdempotencyRecordPO po = idempotencyMapper.selectOne(new QueryWrapper<IdempotencyRecordPO>()
                .eq("tenant_id", tenantId).eq("idempotency_key", key).last("LIMIT 1"));
        if (po != null) {
            po.responseStatus = view.status();
            po.responseJson = writeJson(view);
            idempotencyMapper.updateById(po);
        }
    }

    private RefundView readView(IdempotencyRecordPO idem, ApplyCommand command) {
        try {
            return objectMapper.readValue(idem.responseJson, RefundView.class);
        } catch (Exception e) {
            return query(command.tenantId(), null, command.outRefundNo());
        }
    }

    private RefundView toView(RefundOrderPO po) {
        return new RefundView(po.refundNo, po.outRefundNo, po.payNo, po.amount == null ? 0 : po.amount,
                po.refundableBefore == null ? 0 : po.refundableBefore, po.refundableAfter,
                po.status, po.channelRefundNo);
    }

    private String requestHash(ApplyCommand command) {
        return sha256(String.join("|", command.tenantId(), command.payNo(), command.outRefundNo(),
                Long.toString(command.amount()), command.reasonCode() == null ? "" : command.reasonCode()));
    }

    private void validate(ApplyCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.payNo())
                || isBlank(command.outRefundNo()) || command.amount() <= 0) {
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
