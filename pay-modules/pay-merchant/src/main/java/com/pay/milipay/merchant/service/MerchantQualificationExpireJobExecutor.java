package com.pay.milipay.merchant.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import java.time.LocalDateTime;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * S04：资质到期巡检任务（T-QUALIFICATION-EXPIRE，job_definition V102 登记）。
 * 扫描 30/7 天到期 → 告警；到期 → 资质置 EXPIRED。
 */
@Component
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantQualificationExpireJobExecutor implements JobExecutor {

    private final ObjectProvider<MerchantQualificationService> service;

    public MerchantQualificationExpireJobExecutor(
            ObjectProvider<MerchantQualificationService> service) {
        this.service = service;
    }

    @Override
    public String jobCode() {
        return "T-QUALIFICATION-EXPIRE";
    }

    @Override
    public Result execute(Integer shardNo) {
        MerchantQualificationService impl = service.getIfAvailable();
        if (impl == null) {
            return new Result(false, 0, 0, "qualification service unavailable");
        }
        int processed = impl.expirePatrol(LocalDateTime.now());
        return new Result(true, processed, 0, "qualification patrol processed=" + processed);
    }
}
