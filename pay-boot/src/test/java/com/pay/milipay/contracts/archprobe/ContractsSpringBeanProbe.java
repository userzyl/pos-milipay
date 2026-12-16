package com.pay.milipay.contracts.archprobe;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * ArchUnit 探针 fixture（F10 #1/#8）：契约层故意依赖 Spring 且被 @Component 标注。
 * 条件注解只为避免被 @SpringBootTest 组件扫描注册，不影响注解依赖检测。
 */
@Component
@ConditionalOnProperty(prefix = "arch.probe", name = "enabled", havingValue = "true")
public class ContractsSpringBeanProbe {
}
