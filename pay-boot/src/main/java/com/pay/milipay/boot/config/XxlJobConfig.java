package com.pay.milipay.boot.config;

import com.xxl.job.core.executor.impl.XxlJobSpringExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * XXL-JOB 执行器装配（调度器＝xxl-job-admin）。
 *
 * <p>默认关闭：只有 pay.job.xxl.enabled=true 才注册到调度中心，单元测试/本地无 admin
 * 的上下文不会拉起内嵌服务端口。任务统一由 {@code milipayJob} 处理器按 jobCode 转发，
 * 避免每个任务写一个 @XxlJob 方法。</p>
 */
@Configuration
@ConditionalOnProperty(prefix = "pay.job.xxl", name = "enabled", havingValue = "true")
public class XxlJobConfig {

    private static final Logger log = LoggerFactory.getLogger(XxlJobConfig.class);

    @Bean
    public XxlJobSpringExecutor xxlJobExecutor(
            @Value("${pay.job.xxl.admin-addresses}") String adminAddresses,
            @Value("${pay.job.xxl.appname:milipay-executor}") String appname,
            @Value("${pay.job.xxl.address:}") String address,
            @Value("${pay.job.xxl.ip:}") String ip,
            @Value("${pay.job.xxl.port:9999}") int port,
            @Value("${pay.job.xxl.access-token:}") String accessToken,
            @Value("${pay.job.xxl.log-path:./logs/xxl-job}") String logPath,
            @Value("${pay.job.xxl.log-retention-days:30}") int logRetentionDays) {
        XxlJobSpringExecutor executor = new XxlJobSpringExecutor();
        executor.setAdminAddresses(adminAddresses);
        executor.setAppname(appname);
        executor.setAddress(address);
        executor.setIp(ip);
        executor.setPort(port);
        executor.setAccessToken(accessToken);
        executor.setLogPath(logPath);
        executor.setLogRetentionDays(logRetentionDays);
        log.info("XXL-JOB 执行器已装配 appname={} admin={} port={}", appname, adminAddresses, port);
        return executor;
    }
}
