package com.pay.milipay.merchant.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** P-D3：进件回执轮询（T-APPLYMENT-POLL）。 */
@Component
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class ApplymentPollJobExecutor implements JobExecutor {

    private final MerchantApplymentService service;

    public ApplymentPollJobExecutor(ObjectProvider<MerchantApplymentService> service) {
        this.service = service.getIfAvailable();
    }

    @Override
    public String jobCode() {
        return "T-APPLYMENT-POLL";
    }

    @Override
    public Result execute(Integer shardNo) {
        if (service == null) {
            return new Result(false, 0, 0, "applyment service unavailable");
        }
        int processed = service.pollOnce(100);
        return new Result(true, processed, 0, "polled=" + processed);
    }
}
