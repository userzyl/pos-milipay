package com.pay.milipay.reverse.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.contracts.notify.OutboxApi;
import com.pay.milipay.contracts.settle.PaymentInboundApi;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * F04 / 裁决 9：失败×成功退款（T-20）。
 *
 * <p>消费 outbox {@code abnormal.refund.required}：先按渠道实收金额补记 PAY_IN，
 * 再创建系统退款单执行；两者都幂等，重复投递只退一笔。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.reverse", name = "enabled", havingValue = "true")
public class AbnormalRefundJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(AbnormalRefundJobExecutor.class);
    private static final String EVENT_TYPE = "abnormal.refund.required";

    private final ObjectProvider<OutboxApi> outboxApi;
    private final ObjectProvider<PaymentInboundApi> paymentInboundApi;
    private final RefundService refundService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public AbnormalRefundJobExecutor(ObjectProvider<OutboxApi> outboxApi,
                                     ObjectProvider<PaymentInboundApi> paymentInboundApi,
                                     RefundService refundService) {
        this.outboxApi = outboxApi;
        this.paymentInboundApi = paymentInboundApi;
        this.refundService = refundService;
    }

    @Override
    public String jobCode() {
        return "T-20";
    }

    @Override
    public Result execute(Integer shardNo) {
        OutboxApi outbox = outboxApi == null ? null : outboxApi.getIfAvailable();
        PaymentInboundApi inbound = paymentInboundApi == null ? null
                : paymentInboundApi.getIfAvailable();
        if (outbox == null || inbound == null) {
            return new Result(false, 0, 0, "outbox or inbound api unavailable");
        }
        List<OutboxApi.PendingEvent> events = outbox.pending(EVENT_TYPE, 100);
        int ok = 0;
        int fail = 0;
        for (OutboxApi.PendingEvent event : events) {
            try {
                JsonNode node = objectMapper.readTree(event.payloadJson());
                String tenantId = node.path("tenantId").asText(event.tenantId());
                String payNo = node.path("payNo").asText(event.aggregateId());
                long amount = node.path("channelAmountFen").asLong(0);
                String mchNo = node.path("mchNo").asText(resolveMchNo(tenantId));
                if (amount <= 0) {
                    log.warn("abnormal refund missing channel amount payNo={}", payNo);
                    fail++;
                    continue;
                }
                inbound.postChannelInboundForAbnormal(tenantId, mchNo, payNo, amount);
                refundService.applySystemRefund(new RefundService.SystemRefundCommand(
                        tenantId, mchNo, payNo, amount, "T-20"));
                outbox.markConsumed(event.id(), "abnormal-refund");
                ok++;
            } catch (Exception e) {
                log.warn("abnormal refund failed eventId={}", event.id(), e);
                fail++;
            }
        }
        return new Result(fail == 0, ok, fail, "refunded=" + ok + " failed=" + fail);
    }

    /** 事件载荷未带 mchNo 时按"商户租户 = 商户号"模型回落。 */
    private static String resolveMchNo(String tenantId) {
        return tenantId;
    }
}
