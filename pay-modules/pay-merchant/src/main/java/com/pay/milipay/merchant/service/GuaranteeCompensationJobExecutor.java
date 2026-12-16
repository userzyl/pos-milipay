package com.pay.milipay.merchant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.merchant.repository.GuaranteeFlowRepository;
import com.pay.milipay.merchant.repository.MerchantOutboxMessageRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.model.GuaranteeFlowPO;
import com.pay.milipay.merchant.repository.model.MerchantOutboxMessagePO;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * FIN-09 补偿任务：租户先写成功、平台 guarantee_flow 写失败时，重放 outbox 中的流水。
 */
@Component
@ConditionalOnProperty(prefix = "pay.db", name = "enabled", havingValue = "true")
public class GuaranteeCompensationJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(GuaranteeCompensationJobExecutor.class);
    private static final String EVENT = "guarantee.flow.compensate";

    private final MerchantOutboxMessageRepository outboxMapper;
    private final GuaranteeFlowRepository flowMapper;
    private final ObjectMapper objectMapper;

    public GuaranteeCompensationJobExecutor(MerchantOutboxMessageRepository outboxMapper,
                                            GuaranteeFlowRepository flowMapper,
                                            ObjectMapper objectMapper) {
        this.outboxMapper = outboxMapper;
        this.flowMapper = flowMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public String jobCode() {
        return "T-GUARANTEE-COMPENSATE";
    }

    @Override
    public Result execute(Integer shardNo) {
        List<MerchantOutboxMessagePO> pending = outboxMapper.selectList(
                new Query<MerchantOutboxMessagePO>()
                        .eq("event_type", EVENT).in("status", List.of("PENDING", "FAILED"))
                        .le("next_retry_at", LocalDateTime.now())
                        .orderByAsc("id").last("LIMIT 100"));
        int ok = 0;
        int fail = 0;
        for (MerchantOutboxMessagePO message : pending) {
            try {
                GuaranteeFlowPO flow = objectMapper.readValue(message.payloadJson, GuaranteeFlowPO.class);
                flowMapper.insert(flow);
                message.status = "PUBLISHED";
                message.publishedAt = LocalDateTime.now();
                outboxMapper.update(message, new com.pay.milipay.merchant.repository.Update<MerchantOutboxMessagePO>()
                        .eq("id", message.id).eq("tenant_id", message.tenantId));
                ok++;
            } catch (Exception e) {
                fail++;
                int retry = (message.retryCount == null ? 0 : message.retryCount) + 1;
                message.retryCount = retry;
                message.status = retry >= 5 ? "DEAD" : "FAILED";
                message.nextRetryAt = LocalDateTime.now().plusSeconds(60L * retry);
                message.lastError = e.getClass().getSimpleName();
                outboxMapper.update(message, new com.pay.milipay.merchant.repository.Update<MerchantOutboxMessagePO>()
                        .eq("id", message.id).eq("tenant_id", message.tenantId));
                log.warn("guarantee compensate failed message={} retry={}", message.messageNo, retry, e);
            }
        }
        return new Result(fail == 0, ok, fail, "compensated=" + ok + " failed=" + fail);
    }
}
