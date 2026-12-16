package com.pay.milipay.notify.service;

import com.pay.milipay.isolation.context.TenantContext;
import com.pay.milipay.isolation.context.TenantPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 通知投递轮询（T-24 的进程内实现；生产可切换 XXL-JOB）。失败只记日志，不影响交易。 */
@Component
@ConditionalOnProperty(prefix = "pay.notify", name = "enabled", havingValue = "true")
public class NotifyScheduler {

    private static final Logger log = LoggerFactory.getLogger(NotifyScheduler.class);

    private final NotifyService notifyService;

    public NotifyScheduler(NotifyService notifyService) {
        this.notifyService = notifyService;
    }

    @Scheduled(fixedDelayString = "${pay.notify.poll-ms:60000}")
    public void poll() {
        // 平台级扫描：闸四（pay.isolation.enforce=true）下没有上下文会 fail-closed，
        // 这里显式以平台域运行，避免通知投递被租户校验拦死。
        TenantContext.set(TenantPrincipal.platform("NOTIFY-SCHEDULER"));
        try {
            int processed = notifyService.dispatchDue(50);
            if (processed > 0) {
                log.info("notify dispatch processed={}", processed);
            }
        } catch (RuntimeException e) {
            log.warn("notify dispatch failed", e);
        } finally {
            TenantContext.clear();
        }
    }
}
