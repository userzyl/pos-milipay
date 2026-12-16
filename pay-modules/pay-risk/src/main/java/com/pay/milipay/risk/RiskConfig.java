package com.pay.milipay.risk;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 风控域装配。判定执行器与业务线程隔离：风控超时只放弃该次判定，不能拖住 Web 线程池。
 */
@Configuration
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class RiskConfig {

    /**
     * 判定线程池。守护线程 + 固定 4 线程，避免风控卡死阻塞应用退出或耗尽连接。
     * 池满时由调用方超时预算兜底（fail-closed）。
     */
    @Bean(name = "riskEvaluationExecutor")
    public Executor riskEvaluationExecutor() {
        java.util.concurrent.ExecutorService delegate = Executors.newFixedThreadPool(4, runnable -> {
            Thread thread = new Thread(runnable, "risk-eval");
            thread.setDaemon(true);
            return thread;
        });
        // SEC-01：风控判定在独立线程池执行，必须把提交时的租户上下文带过去。
        return command -> {
            com.pay.milipay.isolation.context.TenantPrincipal context =
                    com.pay.milipay.isolation.context.TenantContext.current();
            delegate.execute(() -> {
                try {
                    if (context != null) {
                        com.pay.milipay.isolation.context.TenantContext.set(context);
                    }
                    command.run();
                } finally {
                    com.pay.milipay.isolation.context.TenantContext.clear();
                }
            });
        };
    }
}
