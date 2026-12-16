package com.pay.milipay.trade.archprobe;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/**
 * ArchUnit 探针 fixture（F10 #15）：业务模块内出现 @SpringBootApplication。
 * 条件注解只为避免被 @SpringBootTest 组件扫描注册为配置类。
 */
@SpringBootApplication
@ConditionalOnProperty(prefix = "arch.probe", name = "enabled", havingValue = "true")
public class AppProbe {
}
