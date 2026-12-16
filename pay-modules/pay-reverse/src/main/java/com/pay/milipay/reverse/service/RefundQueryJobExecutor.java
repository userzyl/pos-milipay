package com.pay.milipay.reverse.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import java.time.LocalDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 退款未知态查单任务（04 退款三段式 / TX-11）：冻结默认 30 分钟未收敛即查单；
 * 仍未知保持冻结并转人工，禁止盲释放。
 */
@Component
@ConditionalOnProperty(prefix = "pay.reverse", name = "enabled", havingValue = "true")
public class RefundQueryJobExecutor implements JobExecutor {

    private final RefundService refundService;

    public RefundQueryJobExecutor(RefundService refundService) {
        this.refundService = refundService;
    }

    @Override
    public String jobCode() {
        return "T-REFUND-QUERY";
    }

    @Override
    public Result execute(Integer shardNo) {
        int converged = refundService.queryPending(LocalDateTime.now().minusMinutes(30));
        return new Result(true, converged, 0, "converged=" + converged);
    }
}
