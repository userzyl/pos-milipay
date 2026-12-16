package com.pay.milipay.notify.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-24 商户回调重投（通知类，§8 / 25 §2.4）。
 *
 * <p>扫描 Outbox 到期的 Webhook 消息，失败按 9 阶退避重试，超过上限转死信。
 * 只统计真实投递结果：没有端点/HTTP 非 200/验签失败都算失败，不得伪造发送成功。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.notify", name = "enabled", havingValue = "true")
public class CallbackRedeliverJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(CallbackRedeliverJobExecutor.class);

    private final NotifyService notifyService;

    public CallbackRedeliverJobExecutor(NotifyService notifyService) {
        this.notifyService = notifyService;
    }

    @Override
    public String jobCode() {
        return "T-24";
    }

    @Override
    public Result execute(Integer shardNo) {
        try {
            NotifyService.DispatchOutcome outcome = notifyService.dispatchDueFor(null, true, 200);
            int failed = outcome.failed() + outcome.dead();
            return new Result(failed == 0, outcome.total(), failed,
                    "published=" + outcome.published() + " failed=" + outcome.failed()
                            + " dead=" + outcome.dead());
        } catch (RuntimeException e) {
            log.warn("T-24 callback redeliver failed", e);
            return new Result(false, 0, 0, "callback dispatch failed: " + e);
        }
    }
}
