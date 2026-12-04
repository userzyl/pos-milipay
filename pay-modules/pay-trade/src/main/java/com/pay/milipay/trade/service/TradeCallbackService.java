package com.pay.milipay.trade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.merchant.AppCredentialApi;
import com.pay.milipay.trade.entity.CallbackRecordPO;
import com.pay.milipay.trade.entity.PayOrderPO;
import com.pay.milipay.trade.entity.PayOrderTracePO;
import com.pay.milipay.trade.mapper.CallbackRecordMapper;
import com.pay.milipay.trade.mapper.PayOrderMapper;
import com.pay.milipay.trade.mapper.PayOrderTraceMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 渠道回调收敛（P2-07）：验签由控制器完成；本服务按 app→tenant 定位订单、金额校验、
 * callback_record 幂等、状态与轨迹收敛；未知态进异常池，不判成功。
 */
@Service
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class TradeCallbackService {

    private final AppCredentialApi appCredentialApi;
    private final PayOrderMapper orderMapper;
    private final PayOrderTraceMapper traceMapper;
    private final CallbackRecordMapper callbackMapper;
    private final AbnormalPoolService abnormalPoolService;
    private final TransactionTemplate transactionTemplate;

    public TradeCallbackService(AppCredentialApi appCredentialApi, PayOrderMapper orderMapper,
                                PayOrderTraceMapper traceMapper, CallbackRecordMapper callbackMapper,
                                AbnormalPoolService abnormalPoolService,
                                TransactionTemplate transactionTemplate) {
        this.appCredentialApi = appCredentialApi;
        this.orderMapper = orderMapper;
        this.traceMapper = traceMapper;
        this.callbackMapper = callbackMapper;
        this.abnormalPoolService = abnormalPoolService;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * @param channel   WXPAY / ALIPAY
     * @param eventId   渠道事件/通知 ID，用于幂等
     * @param appId     应用
     * @param outTradeNo 商户单号
     * @param totalFen  渠道金额
     * @param status    SUCCESS / FAILED / UNKNOWN
     * @return true 表示已收敛或重复回调
     */
    public boolean apply(String channel, String eventId, String appId, String outTradeNo,
                         long totalFen, String status) {
        if (channel == null || appId == null || outTradeNo == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        AppCredentialApi.AppSnapshot app = appCredentialApi.find(appId)
                .orElseThrow(() -> new BizException(CommonErrorCode.APP_NOT_FOUND));
        PayOrderPO order = orderMapper.selectOne(new QueryWrapper<PayOrderPO>()
                .eq("tenant_id", app.tenantId()).eq("out_trade_no", outTradeNo).last("LIMIT 1"));
        String callbackNo = sha256(channel + "|" + eventId);
        CallbackRecordPO existing = callbackMapper.selectOne(new QueryWrapper<CallbackRecordPO>()
                .eq("callback_no", callbackNo).last("LIMIT 1"));
        if (existing != null) {
            return true;
        }
        if (order == null) {
            record(callbackNo, app.tenantId(), channel, null, "PASS", "RETRY", "ORDER_NOT_FOUND");
            return false;
        }
        if (order.amount != null && order.amount != totalFen) {
            record(callbackNo, app.tenantId(), channel, order.payNo, "PASS", "FAIL", "AMOUNT_MISMATCH");
            return false;
        }
        if ("SUCCESS".equals(order.status) || "FAILED".equals(order.status)
                || "CLOSED".equals(order.status)) {
            record(callbackNo, app.tenantId(), channel, order.payNo, "PASS", "IGNORED", "TERMINAL");
            return true;
        }
        transactionTemplate.executeWithoutResult(tx -> {
            record(callbackNo, app.tenantId(), channel, order.payNo, "PASS", "SUCCESS", null);
            String next = switch (status) {
                case "SUCCESS" -> "SUCCESS";
                case "FAILED" -> "FAILED";
                default -> "PAYING";
            };
            PayOrderTracePO trace = new PayOrderTracePO();
            trace.payNo = order.payNo;
            trace.tenantId = order.tenantId;
            trace.fromStatus = order.status;
            trace.toStatus = next;
            trace.source = "CHANNEL";
            trace.channelStatus = status;
            trace.occurredAt = LocalDateTime.now();
            traceMapper.insert(trace);
            order.status = next;
            order.channelStatus = status;
            if ("SUCCESS".equals(next)) {
                order.paidAt = LocalDateTime.now();
            }
            orderMapper.updateById(order);
            if ("UNKNOWN".equals(status)) {
                abnormalPoolService.open(order.payNo, order.tenantId, "UNKNOWN");
            }
        });
        return true;
    }

    private void record(String callbackNo, String tenantId, String channel, String payNo,
                        String verify, String process, String failReason) {
        CallbackRecordPO po = new CallbackRecordPO();
        po.callbackNo = callbackNo;
        po.tenantId = tenantId;
        po.channelCode = channel;
        po.payNo = payNo;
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
