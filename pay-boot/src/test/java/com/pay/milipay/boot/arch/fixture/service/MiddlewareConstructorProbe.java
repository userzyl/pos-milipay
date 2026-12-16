package com.pay.milipay.boot.arch.fixture.service;

import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * ArchUnit 探针 fixture（F10 #14 构造器半边）：非 @Configuration 类通过构造器直接注入中间件客户端，
 * 即使不落字段也必须被捕获。
 */
public class MiddlewareConstructorProbe {

    public MiddlewareConstructorProbe(StringRedisTemplate template) {
        template.hasKey("probe");
    }
}
