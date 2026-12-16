package com.pay.milipay.channel.config;

import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

/** 号源容量 Redis 门面：中间件客户端只在此配置类注入。 */
@Configuration
public class CapacityRedisFacade {

    private static final DefaultRedisScript<Long> RESERVE = new DefaultRedisScript<>(
            "local used=tonumber(redis.call('GET',KEYS[1]) or '0') "
                    + "local limit=tonumber(ARGV[1]) "
                    + "local amount=tonumber(ARGV[2]) "
                    + "if used+amount>limit then return 0 end "
                    + "redis.call('INCRBY',KEYS[1],amount) "
                    + "redis.call('EXPIREAT',KEYS[1],ARGV[3]) "
                    + "return 1", Long.class);

    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>(
            "local used=tonumber(redis.call('GET',KEYS[1]) or '0') "
                    + "if used<=0 then return 0 end "
                    + "local amount=tonumber(ARGV[1]) "
                    + "if used<amount then amount=used end "
                    + "redis.call('DECRBY',KEYS[1],amount) "
                    + "return amount", Long.class);

    private final StringRedisTemplate redisTemplate;

    public CapacityRedisFacade(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /** @param expireAtEpochSeconds 每日额度 key 的过期时刻（次日零点后） */
    public Long reserve(String key, long limitFen, long amountFen, long expireAtEpochSeconds) {
        return redisTemplate.execute(RESERVE, List.of(key),
                String.valueOf(limitFen), String.valueOf(amountFen),
                String.valueOf(expireAtEpochSeconds));
    }

    public Long release(String key, long amountFen) {
        return redisTemplate.execute(RELEASE, List.of(key), String.valueOf(amountFen));
    }

    /** 读取当日已用额度（分）；Redis 不可用/未启用返回 0（M01：不能因 Redis 故障让路由全灭）。 */
    public Long used(String key) {
        try {
            String used = redisTemplate.opsForValue().get(key);
            return used == null || used.isBlank() ? 0L : Long.parseLong(used);
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    /** 确认幂等标记：首次返回 true，重复确认返回 false。 */
    public boolean confirmOnce(String bizKey) {
        Boolean first = redisTemplate.opsForValue()
                .setIfAbsent(bizKey, "1", java.time.Duration.ofDays(2));
        return Boolean.TRUE.equals(first);
    }
}
