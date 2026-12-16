package com.pay.milipay.notify.config;

import java.time.Duration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

/** 通知频控 Redis 门面；Redis 不可用时不阻断投递。 */
@Configuration
public class NotifyRedisFacade {

    private final StringRedisTemplate redisTemplate;

    public NotifyRedisFacade(ObjectProvider<StringRedisTemplate> provider) {
        this.redisTemplate = provider.getIfAvailable();
    }

    public boolean rateLimited(String key, int maxPerMinute) {
        if (redisTemplate == null) {
            return false;
        }
        try {
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redisTemplate.expire(key, Duration.ofMinutes(2));
            }
            return count != null && count > maxPerMinute;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
