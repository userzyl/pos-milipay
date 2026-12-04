package com.pay.milipay.channel.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

/**
 * 号源容量 Redis+Lua 预占（02/16 §3.2）。DB 只是额度真相的最终记录，并发预占必须在 Redis 原子执行，
 * 不能"先查 DB 再扣"；否则并发下会超卖。
 *
 * <p>单日键 {@code capacity:{sourceNo}:{yyyyMMdd}}，TTL 到次日；Lua 返回 1=成功，0=额度不足。
 * 真实资金入账仍以 DB 流水为准，预占失败必须拒绝下单。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class CapacityReservationService {

    private static final DefaultRedisScript<Long> RESERVE = new DefaultRedisScript<>(
            "local used=tonumber(redis.call('GET',KEYS[1]) or '0') "
                    + "local limit=tonumber(ARGV[1]) "
                    + "local amount=tonumber(ARGV[2]) "
                    + "if used+amount>limit then return 0 end "
                    + "redis.call('INCRBY',KEYS[1],amount) "
                    + "redis.call('EXPIRE',KEYS[1],ARGV[3]) "
                    + "return 1", Long.class);

    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>(
            "local used=tonumber(redis.call('GET',KEYS[1]) or '0') "
                    + "if used<=0 then return 0 end "
                    + "local amount=tonumber(ARGV[1]) "
                    + "if used<amount then amount=used end "
                    + "redis.call('DECRBY',KEYS[1],amount) "
                    + "return amount", Long.class);

    private final StringRedisTemplate redisTemplate;

    public CapacityReservationService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public boolean reserve(String sourceNo, long limitFen, long amountFen, long ttlSeconds) {
        if (amountFen <= 0) throw new IllegalArgumentException("amount must be positive");
        Long result = redisTemplate.execute(RESERVE, java.util.List.of(key(sourceNo)),
                String.valueOf(limitFen), String.valueOf(amountFen), String.valueOf(ttlSeconds));
        return result != null && result == 1L;
    }

    public long release(String sourceNo, long amountFen) {
        Long released = redisTemplate.execute(RELEASE, java.util.List.of(key(sourceNo)),
                String.valueOf(amountFen));
        return released == null ? 0L : released;
    }

    public String key(String sourceNo) {
        return "capacity:" + sourceNo + ":" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
    }
}
