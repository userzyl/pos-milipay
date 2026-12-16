package com.pay.milipay.common.archprobe;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** ArchUnit 探针 fixture（F10 #6）：pay-common 故意依赖 Spring。 */
@Component
@ConditionalOnProperty(prefix = "arch.probe", name = "enabled", havingValue = "true")
public class CommonSpringProbe {
}
