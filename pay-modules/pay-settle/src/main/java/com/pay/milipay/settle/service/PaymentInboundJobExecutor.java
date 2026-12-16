package com.pay.milipay.settle.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.contracts.notify.OutboxApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 支付成功入账任务（FIN-01/FIN-02）：消费 outbox 的 PAY_SUCCESS，逐笔落 PAY_IN 凭证。
 *
 * <p>顺序语义：只在上游订单事务提交后才有 outbox 行，因此不会出现“先入账后落单”；
 * 单条失败不标记已消费，下一轮重试；幂等由 voucher(ref_no=pay_no, biz_type=PAY_IN) 保证。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class PaymentInboundJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(PaymentInboundJobExecutor.class);
    private static final String EVENT_TYPE = "payment.success";
    private static final int BATCH_SIZE = 100;

    private final OutboxApi outboxApi;
    private final PaymentInboundService paymentInboundService;
    private final ObjectMapper objectMapper;

    public PaymentInboundJobExecutor(ObjectProvider<OutboxApi> outboxApi,
                                     PaymentInboundService paymentInboundService,
                                     ObjectMapper objectMapper) {
        this.outboxApi = outboxApi.getIfAvailable();
        this.paymentInboundService = paymentInboundService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String jobCode() {
        return "T-SETTLE-PAYIN";
    }

    @Override
    public Result execute(Integer shardNo) {
        if (outboxApi == null) {
            return new Result(false, 0, 0, "outbox api unavailable");
        }
        int posted = 0;
        int failed = 0;
        for (OutboxApi.PendingEvent event : outboxApi.pending(EVENT_TYPE, BATCH_SIZE)) {
            try {
                JsonNode payload = objectMapper.readTree(event.payloadJson());
                String tenantId = text(payload, "tenant_id");
                String mchNo = text(payload, "mch_no");
                String payNo = text(payload, "pay_no");
                long paid = payload.path("paid_amount").asLong(0);
                long fee = payload.path("mch_fee").asLong(0);
                paymentInboundService.postPayIn(tenantId, mchNo, payNo, paid, fee);
                outboxApi.markConsumed(event.id(), "settle-pay-in");
                posted++;
            } catch (Exception e) {
                failed++;
                log.warn("PAY_IN 入账失败 outboxId={} err={}", event.id(), e.toString());
            }
        }
        return new Result(failed == 0, posted, failed, "posted=" + posted + " failed=" + failed);
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
