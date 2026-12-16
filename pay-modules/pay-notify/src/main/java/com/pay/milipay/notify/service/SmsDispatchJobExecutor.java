package com.pay.milipay.notify.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-26 短信推送（通知类，§8 / 25 §2.4）。
 *
 * <p>只投递 SMS 通道消息。短信服务商未配置时返回 <b>失败</b> 并写
 * {@code CHANNEL_NOT_CONFIGURED}，同时保留队列等待配置后补发；绝不把"未发送"记成成功。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.notify", name = "enabled", havingValue = "true")
public class SmsDispatchJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(SmsDispatchJobExecutor.class);

    private final NotifyService notifyService;

    public SmsDispatchJobExecutor(NotifyService notifyService) {
        this.notifyService = notifyService;
    }

    @Override
    public String jobCode() {
        return "T-26";
    }

    @Override
    public Result execute(Integer shardNo) {
        try {
            if (!notifyService.channelConfigured("SMS")) {
                NotifyService.DispatchOutcome backlog = notifyService.dispatchChannel("SMS", 1);
                return new Result(false, 0, backlog.failed(),
                        "SMS CHANNEL_NOT_CONFIGURED backlog=" + backlog.failed());
            }
            NotifyService.DispatchOutcome outcome = notifyService.dispatchChannel("SMS", 200);
            if (outcome.total() == 0) {
                return new Result(true, 0, 0, "SMS channel configured, no due message");
            }
            int failed = outcome.failed() + outcome.dead();
            return new Result(failed == 0, outcome.total(), failed,
                    "sent=" + outcome.published() + " failed=" + outcome.failed()
                            + " dead=" + outcome.dead());
        } catch (RuntimeException e) {
            log.warn("T-26 sms dispatch failed", e);
            return new Result(false, 0, 0, "SMS dispatch failed: " + e);
        }
    }
}
