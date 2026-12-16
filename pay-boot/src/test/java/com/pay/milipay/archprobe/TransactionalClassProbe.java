package com.pay.milipay.archprobe;

import org.springframework.transaction.annotation.Transactional;

/** ArchUnit 探针 fixture（F10 #12）：service.impl 之外的类级事务注解。 */
@Transactional
public class TransactionalClassProbe {
}
