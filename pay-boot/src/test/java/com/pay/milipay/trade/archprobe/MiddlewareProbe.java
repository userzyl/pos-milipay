package com.pay.milipay.trade.archprobe;

import org.springframework.data.redis.core.StringRedisTemplate;

/** ArchUnit 探针 fixture（F10 #14）：非 @Configuration 类直接持有中间件客户端。 */
public class MiddlewareProbe {

    private final StringRedisTemplate redisTemplate = null;

    public StringRedisTemplate template() {
        return redisTemplate;
    }
}
