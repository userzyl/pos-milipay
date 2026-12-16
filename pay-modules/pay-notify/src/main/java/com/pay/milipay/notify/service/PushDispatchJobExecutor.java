package com.pay.milipay.notify.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-27 消息推送（通知类，§8 / 25 §2.4）。
 *
 * <p>只投递 PUSH 通道消息。推送服务未配置时返回失败原因 {@code CHANNEL_NOT_CONFIGURED}，
 * 保留队列等待配置后补发，不伪造发送成功。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.notify", name = "enabled", havingValue = "true")
public class PushDispatchJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(PushDispatchJobExecutor.class);

    private final NotifyService notifyService;

    public PushDispatchJobExecutor(NotifyService notifyService) {
        this.notifyService = notifyService;
    }

    @Override
    public String jobCode() {
        return "T-27";
    }

    @Override
    public Result execute(Integer shardNo) {
        try {
            if (!notifyService.channelConfigured("PUSH")) {
                NotifyService.DispatchOutcome backlog = notifyService.dispatchChannel("PUSH", 1);
                return new Result(false, 0, backlog.failed(),
                        "PUSH CHANNEL_NOT_CONFIGURED backlog=" + backlog.failed());
            }
            NotifyService.DispatchOutcome outcome = notifyService.dispatchChannel("PUSH", 200);
            if (outcome.total() == 0) {
                return new Result(true, 0, 0, "PUSH channel configured, no due message");
            }
            int failed = outcome.failed() + outcome.dead();
            return new Result(failed == 0, outcome.total(), failed,
                    "sent=" + outcome.published() + " failed=" + outcome.failed()
                            + " dead=" + outcome.dead());
        } catch (RuntimeException e) {
            log.warn("T-27 push dispatch failed", e);
            return new Result(false, 0, 0, "PUSH dispatch failed: " + e);
        }
    }
}
