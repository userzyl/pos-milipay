package com.pay.milipay.merchant.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import java.time.LocalDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** CHN-07：KYC 定期复评任务，把到期 APPROVED 置为 REVIEW_DUE。 */
@Component
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class KycReviewJobExecutor implements JobExecutor {

    private final KycService kycService;

    public KycReviewJobExecutor(KycService kycService) {
        this.kycService = kycService;
    }

    @Override
    public String jobCode() {
        return "T-KYC-REVIEW";
    }

    @Override
    public Result execute(Integer shardNo) {
        int due = kycService.markReviewsDue(LocalDateTime.now());
        return new Result(true, due, 0, "kyc review due=" + due);
    }
}
