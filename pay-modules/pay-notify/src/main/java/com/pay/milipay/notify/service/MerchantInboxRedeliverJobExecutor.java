package com.pay.milipay.notify.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-25 商户通知补投（通知类，§8 / 25 §2.4）。
 *
 * <p>扫描 INBOX（站内信/商户通知）队列中仍待投递的消息并重试。发布即完成的站内信
 * 不会重复发送；无积压时返回成功 0 条并写清原因。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.notify", name = "enabled", havingValue = "true")
public class MerchantInboxRedeliverJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(MerchantInboxRedeliverJobExecutor.class);

    private final NotifyService notifyService;

    public MerchantInboxRedeliverJobExecutor(NotifyService notifyService) {
        this.notifyService = notifyService;
    }

    @Override
    public String jobCode() {
        return "T-25";
    }

    @Override
    public Result execute(Integer shardNo) {
        try {
            NotifyService.DispatchOutcome outcome = notifyService.dispatchDueFor("INBOX", false, 200);
            if (outcome.total() == 0) {
                return new Result(true, 0, 0, "no pending merchant inbox message");
            }
            int failed = outcome.failed() + outcome.dead();
            return new Result(failed == 0, outcome.total(), failed,
                    "published=" + outcome.published() + " failed=" + outcome.failed()
                            + " dead=" + outcome.dead());
        } catch (RuntimeException e) {
            log.warn("T-25 merchant inbox redeliver failed", e);
            return new Result(false, 0, 0, "merchant inbox dispatch failed: " + e);
        }
    }
}
