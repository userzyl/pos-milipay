package com.pay.milipay.archprobe.domain;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** ArchUnit 探针 fixture（F10 #3）：domain 故意依赖 Spring。 */
@Component
@ConditionalOnProperty(prefix = "arch.probe", name = "enabled", havingValue = "true")
public class DomainSpringProbe {
}
