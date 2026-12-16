package com.pay.milipay.access.config;

import java.time.Duration;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

/** 接入层 Redis 门面：中间件客户端只在此配置类注入。 */
@Configuration
public class AccessRedisFacade {

    private static final DefaultRedisScript<Long> QPS_SCRIPT = new DefaultRedisScript<>(
            "local c = redis.call('INCR', KEYS[1]); "
                    + "if c == 1 then redis.call('EXPIRE', KEYS[1], 2) end; return c;", Long.class);

    private final StringRedisTemplate redisTemplate;

    public AccessRedisFacade(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public Long incrementQps(String key) {
        return redisTemplate.execute(QPS_SCRIPT, List.of(key), "1");
    }

    public boolean reserveNonce(String key, Duration ttl) {
        Boolean first = redisTemplate.opsForValue().setIfAbsent(key, "1", ttl);
        return Boolean.TRUE.equals(first);
    }
}
