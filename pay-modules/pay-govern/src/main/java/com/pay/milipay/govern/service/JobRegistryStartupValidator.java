package com.pay.milipay.govern.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 任务登记与执行器一致性校验（M07）。
 *
 * <p>登记表 ENABLED 的任务必须有执行器；执行器的 jobCode 必须在登记表。默认 FAIL
 * （生产漏配直接启动失败）；无库 CI 由查询异常安全跳过，升级期可显式配置
 * {@code pay.govern.job-registry-check=WARN} 临时降级。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class JobRegistryStartupValidator implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(JobRegistryStartupValidator.class);

    private final JobDefinitionService definitionService;
    private final List<JobExecutor> executors;
    private final String mode;

    public JobRegistryStartupValidator(JobDefinitionService definitionService,
                                       List<JobExecutor> executors,
                                       @Value("${pay.govern.job-registry-check:FAIL}") String mode) {
        this.definitionService = definitionService;
        this.executors = executors;
        this.mode = mode == null ? "FAIL" : mode.trim().toUpperCase();
    }

    @Override
    public void afterSingletonsInstantiated() {
        List<JobDefinitionService.JobDefView> defs;
        try {
            defs = definitionService.list();
        } catch (RuntimeException e) {
            log.warn("job registry check skipped: definitions unavailable", e);
            return;
        }
        if (defs == null || defs.isEmpty()) {
            // M07 P2：空表"跳过"必须留痕——job_definition 未初始化（迁移未跑）时，
            // 一致性校验被静默绕过会让"ENABLED 无执行器"漏检到运行期。
            log.warn("job registry check skipped: job_definition is empty "
                    + "(迁移未执行或登记表未初始化，一致性校验未生效)");
            return;
        }
        Map<String, JobExecutor> byCode = new LinkedHashMap<>();
        for (JobExecutor executor : executors) {
            byCode.put(executor.jobCode(), executor);
        }
        StringBuilder problems = new StringBuilder();
        for (JobDefinitionService.JobDefView def : defs) {
            if ("ENABLED".equals(def.status()) && !byCode.containsKey(def.jobCode())) {
                problems.append("ENABLED 无执行器: ").append(def.jobCode()).append("; ");
            }
        }
        for (JobExecutor executor : executors) {
            boolean registered = defs.stream()
                    .anyMatch(def -> def.jobCode().equals(executor.jobCode()));
            if (!registered) {
                problems.append("执行器未登记: ").append(executor.jobCode()).append("; ");
            }
        }
        if (problems.length() == 0) {
            return;
        }
        String message = "任务登记/执行器不一致： " + problems;
        if ("FAIL".equals(mode)) {
            throw new IllegalStateException(message);
        }
        log.warn(message);
    }
}
