package com.pay.milipay.boot.arch.fixture.service;

import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * ArchUnit 探针 fixture（F10 #14）：非 @Configuration 类用 ObjectProvider 包装中间件客户端，
 * 也必须被字段规则捕获。
 */
public class MiddlewareProviderProbe {

    private final org.springframework.beans.factory.ObjectProvider<StringRedisTemplate> provider = null;

    public StringRedisTemplate template() {
        return provider.getIfAvailable();
    }
}
