package com.pay.milipay.trade.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** T-21 异常池巡检：24h 到期只落 IGNORED/REGISTERED，不改交易状态。 */
@Component
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class AbnormalPoolJobExecutor implements JobExecutor {

    private final AbnormalPoolService abnormalPoolService;

    public AbnormalPoolJobExecutor(AbnormalPoolService abnormalPoolService) {
        this.abnormalPoolService = abnormalPoolService;
    }

    @Override
    public String jobCode() {
        return "T-21";
    }

    @Override
    public Result execute(Integer shardNo) {
        int closed = abnormalPoolService.autoCloseExpired(java.time.LocalDateTime.now());
        return new Result(true, closed, 0, "closed=" + closed);
    }
}
