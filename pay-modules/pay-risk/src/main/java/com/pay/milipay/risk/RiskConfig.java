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
    @Bean(name = "riskEvaluationExecutor", destroyMethod = "shutdown")
    public Executor riskEvaluationExecutor() {
        return Executors.newFixedThreadPool(4, runnable -> {
            Thread thread = new Thread(runnable, "risk-eval");
            thread.setDaemon(true);
            return thread;
        });
    }
}
