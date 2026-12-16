package com.pay.milipay.trade.service.impl;

import com.pay.milipay.trade.domain.statemachine.PaymentState;
import com.pay.milipay.trade.domain.statemachine.PaymentStateMachine;

import com.pay.milipay.trade.repository.Query;
import com.pay.milipay.trade.repository.Update;
import com.pay.milipay.trade.service.*;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.merchant.AppCredentialApi;
import com.pay.milipay.contracts.notify.NotifyApi;
import com.pay.milipay.kernel.state.TransitionDecision;
import com.pay.milipay.trade.repository.model.CallbackRecordPO;
import com.pay.milipay.trade.repository.model.PayOrderPO;
import com.pay.milipay.trade.repository.model.PayOrderTracePO;
import com.pay.milipay.trade.repository.CallbackRecordRepository;
import com.pay.milipay.trade.repository.PayOrderRepository;
import com.pay.milipay.trade.repository.PayOrderTraceRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 渠道回调收敛（P2-07）：验签由控制器完成；本服务按平台 pay_no 定位订单、金额校验、
 * callback_record 幂等、状态与轨迹收敛；未知态进异常池，不判成功。
 *
 * <p>渠道下发给渠道的 out_trade_no 是平台 payNo（见 WxPayAdapter/AlipayAdapter），
 * 因此回调优先按 pay_no 查单；旧逻辑按 mch_app.app_id + pay_order.out_trade_no 查单，
 * 会因“渠道 appid 不是平台 app_id、out_trade_no 不是商户业务单号”而找不到订单。</p>
 *
 * <p>F03：同步返回、查单收敛、回调三条路径使用同一金额口径——先比对渠道订单金额，
 * 不一致不改状态并进 {@code AMOUNT_MISMATCH} 异常池。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class TradeCallbackServiceImpl implements TradeCallbackService {

    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(TradeCallbackServiceImpl.class);

    private final AppCredentialApi appCredentialApi;
    private final PayOrderRepository orderMapper;
    private final PayOrderTraceRepository traceMapper;
    private final CallbackRecordRepository callbackMapper;
    private final AbnormalPoolService abnormalPoolService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectProvider<NotifyApi> notifyApiProvider;

    /** CHN-03：异步成功回调也要确认号源用量；模块未装配时不影响回调。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.contracts.channel.CapacityReservationApi capacityReservationApi;

    /** P1-13：回调收敛成功后把成功视图写进幂等记录；未装配（单测）时跳过。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.trade.repository.IdempotencyRecordRepository idempotencyMapper;

    /** P1-13：成功视图序列化；未装配（单测）时跳过。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    /**
     * S05："两单同成功"（旧单已失败/关闭，迟到成功回调）如实入账的入口；
     * 未装配（单测/过渡期）时跳过入账，仅进异常池。
     */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.contracts.settle.PaymentInboundApi paymentInboundApi;

    public TradeCallbackServiceImpl(AppCredentialApi appCredentialApi, PayOrderRepository orderMapper,
                                PayOrderTraceRepository traceMapper, CallbackRecordRepository callbackMapper,
                                AbnormalPoolService abnormalPoolService,
                                TransactionTemplate transactionTemplate,
                                ObjectProvider<NotifyApi> notifyApiProvider) {
        this.appCredentialApi = appCredentialApi;
        this.orderMapper = orderMapper;
        this.traceMapper = traceMapper;
        this.callbackMapper = callbackMapper;
        this.abnormalPoolService = abnormalPoolService;
        this.transactionTemplate = transactionTemplate;
        this.notifyApiProvider = notifyApiProvider;
    }

    /**
     * @param channel   WXPAY / ALIPAY
     * @param eventId   渠道事件/通知 ID，用于幂等
     * @param appId     渠道回传的 appid（不保证等于平台应用标识，仅作旧路径兜底）
     * @param outTradeNo 渠道回传的 out_trade_no；当前实现等于平台 payNo
     * @param totalFen  渠道金额
     * @param status    SUCCESS / FAILED / UNKNOWN
     * @return true 表示已收敛或重复回调
     */
    public boolean apply(String tenantId, String channel, String eventId, String appId,
                         String outTradeNo, long totalFen, String status) {
        // M04：回调入口主体是受限 CALLBACK 角色，收敛订单必须切到"订单租户"主体，
        // 否则 TenantSqlGuard 会按受限白名单拒绝带租户谓词的 pay_order 读写。
        com.pay.milipay.isolation.context.TenantPrincipal orderPrincipal =
                com.pay.milipay.isolation.context.TenantPrincipal.systemActAs(
                        tenantId, com.pay.milipay.isolation.context.DataScope.MERCHANT);
        CallbackMetaContext.Meta meta = CallbackMetaContext.current();
        boolean[] result = new boolean[1];
        com.pay.milipay.isolation.context.TenantContext.runAs(orderPrincipal,
                () -> result[0] = doApply(tenantId, channel, eventId, appId, outTradeNo,
                        totalFen, status, meta));
        return result[0];
    }

    private boolean doApply(String tenantId, String channel, String eventId, String appId,
                            String outTradeNo, long totalFen, String status,
                            CallbackMetaContext.Meta meta) {
        if (tenantId == null || tenantId.isBlank() || channel == null || outTradeNo == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        CallbackMetaContext.Meta safeMeta = meta == null
                ? CallbackMetaContext.Meta.empty() : meta;
        // TRD-01 冲突一（走 A）：callback_no 固定 32 位十六进制，与 26 T-41 VARCHAR(32) 对齐。
        // P0-B：主体是 systemActAs(tenantId, MERCHANT)，callback_record 属 TENANT_PRIVATE，
        // 闸四对 MERCHANT 主体要求显式 tenant_id 谓词（callback_no 对同一渠道事件恒同租户，
        // 加谓词不改变幂等语义）。
        String callbackNo = sha256(channel + "|" + eventId).substring(0, 32);
        CallbackRecordPO existing = callbackMapper.selectOne(new Query<CallbackRecordPO>()
                .eq("tenant_id", tenantId).eq("callback_no", callbackNo).last("LIMIT 1"));
        if (existing != null) {
            return true;
        }

        PayOrderPO order = findOrder(tenantId, outTradeNo);
        if (order == null) {
            record(callbackNo, tenantId, channel, null, "PASS", "RETRY", "ORDER_NOT_FOUND",
                    safeMeta, totalFen);
            return false;
        }
        if (order.amount != null && order.amount != totalFen) {
            record(callbackNo, order.tenantId, channel, order.payNo, "PASS", "FAIL",
                    "AMOUNT_MISMATCH", safeMeta, totalFen);
            abnormalPoolService.open(order.payNo, order.tenantId, "AMOUNT_MISMATCH", totalFen);
            return false;
        }

        PaymentState current = PaymentState.valueOf(order.status);
        String target = PaymentStateMachine.channelStatus(status);
        if (isTerminal(current)) {
            boolean successLike = "SUCCESS".equals(current.name())
                    || "PARTIAL_REFUNDED".equals(current.name())
                    || "REFUNDED".equals(current.name());
            boolean targetSuccess = "SUCCESS".equals(target);
            boolean conflict = (successLike && !targetSuccess)
                    || (("FAILED".equals(current.name()) || "CLOSED".equals(current.name()))
                    && targetSuccess);
            if (conflict) {
                record(callbackNo, order.tenantId, channel, order.payNo, "PASS", "FAIL",
                        "STATUS_CONFLICT", safeMeta, totalFen);
                if (!successLike) {
                    // S05 / 09 §9.5"两单同成功"：本地失败/关闭 × 渠道成功 = 用户已被扣款。
                    // 如实入账（补 PAY_IN，独立幂等键）+ 异常池 DUPLICATE_PAID + 发布
                    // payment.duplicate_paid；**不自动退款**，订单保持既有终态不翻转，
                    // 由人工按异常池处置（§9.3"已成两单的进异常池人工处置"）。
                    duplicatePaid(order, channel, totalFen);
                } else {
                    // 成功 × 失败（补单矩阵 #4）：认知矛盾，不改状态、池 STATUS_CONFLICT、转人工。
                    abnormalPoolService.open(order.payNo, order.tenantId, "STATUS_CONFLICT", totalFen);
                }
            } else {
                record(callbackNo, order.tenantId, channel, order.payNo, "PASS", "IGNORED",
                        "TERMINAL", safeMeta, totalFen);
            }
            return true;
        }

        TransitionDecision decision = PaymentStateMachine.transitionTo(current, target);
        if (!decision.allowed()) {
            record(callbackNo, order.tenantId, channel, order.payNo, "PASS", "FAIL",
                    "ILLEGAL_TRANSITION", safeMeta, totalFen);
            abnormalPoolService.open(order.payNo, order.tenantId, "STATUS_CONFLICT", totalFen);
            return true;
        }

        try {
            transactionTemplate.executeWithoutResult(tx -> {
                record(callbackNo, order.tenantId, channel, order.payNo, "PASS", "SUCCESS", null,
                        safeMeta, totalFen);
                PayOrderTracePO trace = new PayOrderTracePO();
                trace.payNo = order.payNo;
                trace.tenantId = order.tenantId;
                trace.fromStatus = order.status;
                trace.toStatus = decision.nextState();
                trace.source = "CHANNEL";
                trace.channelStatus = status;
                trace.occurredAt = LocalDateTime.now();
                traceMapper.insert(trace);
                order.status = decision.nextState();
                order.channelStatus = status;
                if ("SUCCESS".equals(decision.nextState())) {
                    order.paidAt = LocalDateTime.now();
                    if (order.paidAmount == null) {
                        order.paidAmount = totalFen;
                    }
                }
                orderMapper.update(order, new Update<PayOrderPO>()
                        .eq("id", order.id).eq("tenant_id", order.tenantId));
                if ("UNKNOWN".equals(status)) {
                    abnormalPoolService.open(order.payNo, order.tenantId, "UNKNOWN", totalFen);
                }
            });
        } catch (org.springframework.dao.DuplicateKeyException duplicate) {
            // 并发同事件：唯一键兜底，按已处理返回，由渠道停止重投。
            return true;
        }
        if ("SUCCESS".equals(decision.nextState()) && capacityReservationApi != null
                && order.sourceId != null && !order.sourceId.isBlank()) {
            try {
                capacityReservationApi.confirm(order.sourceId,
                        order.paidAmount == null ? order.amount : order.paidAmount, order.payNo);
            } catch (RuntimeException e) {
                // 回调已落库，确认失败不能影响回执；留给对账/补数处理。
            }
        }
        if ("SUCCESS".equals(decision.nextState())) {
            // P1-13：回调收敛成功也要把成功视图定格进幂等记录，
            // 否则商户重放拿到的是渠道调用前的 INIT 请求快照。
            TradeOrderServiceImpl.updateIdempotentResponse(idempotencyMapper, objectMapper,
                    order.tenantId, order.mchNo, order.idempotencyKey, toView(order));
        }
        publish(order, status);
        return true;
    }

    /** P1-13：由已收敛订单构造重放用的成功视图（口径与 TradeOrderServiceImpl.toView 一致）。 */
    private static TradeOrderService.OrderView toView(PayOrderPO po) {
        return new TradeOrderService.OrderView(po.payNo, po.outTradeNo, po.mchNo, po.appId,
                po.scene, po.amount, po.fee == null ? 0 : po.fee, po.paidAmount, po.channelCode,
                po.sourceId, po.status, po.channelStatus, po.expireAt, po.paidAt, po.createdAt,
                java.util.Map.of(), po.channelOrderNo);
    }

    /**
     * S05 / 09 §9.5"两单同成功"：本地失败/关闭 × 渠道迟到成功。
     * 如实入账（补 PAY_IN，独立幂等键，不与正常入账互相吞）→ 异常池 DUPLICATE_PAID →
     * 发布 outbox 事件 {@code payment.duplicate_paid}。不自动退款、不改订单状态；
     * 发布/入账失败只告警，不影响回调应答（渠道侧已有成功事实，重投由幂等挡住）。
     */
    private void duplicatePaid(PayOrderPO order, String channel, long totalFen) {
        log.warn("duplicate paid detected payNo={} channel={} amount={}",
                order.payNo, channel, totalFen);
        if (paymentInboundApi != null && totalFen > 0) {
            try {
                // 独立幂等键（DP-IN 风格）：ref_no=payNo + biz_type=PAY_IN 去重，重复回调不重复记账。
                paymentInboundApi.postChannelInboundForAbnormal(order.tenantId, order.mchNo,
                        order.payNo, totalFen);
            } catch (RuntimeException e) {
                log.warn("duplicate paid inbound failed payNo={}", order.payNo, e);
            }
        }
        abnormalPoolService.open(order.payNo, order.tenantId, "DUPLICATE_PAID", totalFen);
        com.pay.milipay.contracts.notify.NotifyApi api =
                notifyApiProvider == null ? null : notifyApiProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        try {
            api.publish(new com.pay.milipay.contracts.notify.NotifyApi.NotifyEvent(
                    order.tenantId, "PAY_ORDER", order.payNo, "payment.duplicate_paid",
                    PaymentEventPayloads.of(order.payNo, order.tenantId, order.mchNo, "SUCCESS",
                            totalFen, order.fee == null ? 0L : order.fee, order.channelCode, null)));
        } catch (RuntimeException e) {
            log.warn("duplicate paid event publish failed payNo={}", order.payNo, e);
        }
    }

    /** 回调优先按平台 pay_no 查单；找不到时兼容旧的 appId + out_trade_no 路径。 */
    private PayOrderPO findOrder(String tenantId, String outTradeNo) {
        return orderMapper.selectByTenantAndPayNo(tenantId, outTradeNo);
    }

    /** M04：回调解密前按全局唯一 pay_no 反查订单租户（受控豁免查询）。 */
    public String tenantIdOfPayNo(String payNo) {
        if (payNo == null || payNo.isBlank()) {
            return null;
        }
        return orderMapper.selectTenantIdByPayNo(payNo);
    }

    @Override
    public void recordVerificationFailure(String tenantId, String channel, String eventId,
                                          String reason, String sourceNo) {
        String callbackNo = sha256(channel + "|" + eventId).substring(0, 32);
        try {
            CallbackRecordPO po = new CallbackRecordPO();
            po.callbackNo = callbackNo;
            po.tenantId = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
            po.channelCode = channel;
            po.rawRef = sourceNo == null ? null : "source:" + sourceNo;
            po.notifyId = eventId;
            po.channelTradeNo = eventId;
            po.sourceNo = sourceNo;
            po.verifyResult = "FAIL";
            po.processResult = "RETRY";
            po.failReason = reason;
            po.retryCount = 0;
            po.receivedAt = LocalDateTime.now();
            po.processedAt = LocalDateTime.now();
            callbackMapper.insert(po);
        } catch (RuntimeException e) {
            // 落库失败不得影响对渠道的 401/fail 应答
        }
    }

    private String tenantOf(String appId) {
        if (appId == null || appId.isBlank()) {
            return null;
        }
        return appCredentialApi.find(appId).map(AppCredentialApi.AppSnapshot::tenantId).orElse(null);
    }

    private static boolean isTerminal(PaymentState state) {
        return state == PaymentState.SUCCESS || state == PaymentState.FAILED
                || state == PaymentState.CLOSED || state == PaymentState.REFUNDED
                || state == PaymentState.PARTIAL_REFUNDED;
    }

    private void publish(PayOrderPO order, String status) {
        NotifyApi api = notifyApiProvider == null ? null : notifyApiProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        String eventType = "SUCCESS".equals(status) ? "payment.success"
                : "FAILED".equals(status) ? "payment.failed" : "payment.processing";
        try {
            long paidAmount = order.paidAmount == null ? (order.amount == null ? 0L : order.amount) : order.paidAmount;
            long mchFee = order.fee == null ? 0L : order.fee;
            api.publish(new NotifyApi.NotifyEvent(order.tenantId, "PAY_ORDER", order.payNo, eventType,
                    PaymentEventPayloads.of(order.payNo, order.tenantId, order.mchNo, status,
                            paidAmount, mchFee, order.channelCode, order.paidAt)));
        } catch (RuntimeException e) {
            // 通知只出不进；发布失败不影响回调响应。
        }
    }

    private void record(String callbackNo, String tenantId, String channel, String payNo,
                        String verify, String process, String failReason,
                        CallbackMetaContext.Meta meta, long totalFen) {
        CallbackMetaContext.Meta safeMeta = meta == null
                ? CallbackMetaContext.Meta.empty() : meta;
        CallbackRecordPO po = new CallbackRecordPO();
        po.callbackNo = callbackNo;
        po.tenantId = tenantId;
        po.channelCode = channel;
        po.payNo = payNo;
        po.notifyId = safeMeta.notifyId();
        po.outTradeNo = safeMeta.outTradeNo();
        po.channelTradeNo = safeMeta.channelTradeNo();
        po.amount = safeMeta.amount() != null ? safeMeta.amount() : totalFen;
        po.sourceNo = safeMeta.sourceNo();
        po.clientIp = safeMeta.clientIp();
        po.costMs = safeMeta.costMs();
        po.traceId = com.pay.milipay.common.trace.TraceContext.traceId();
        po.verifyResult = verify;
        po.processResult = process;
        po.failReason = failReason;
        po.retryCount = 0;
        po.receivedAt = LocalDateTime.now();
        po.processedAt = LocalDateTime.now();
        callbackMapper.insert(po);
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
