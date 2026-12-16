package com.pay.milipay.channel.service.impl;

import java.time.LocalDate;
import com.pay.milipay.channel.service.*;
import java.time.format.DateTimeFormatter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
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
public class CapacityReservationServiceImpl implements CapacityReservationService {


    private final com.pay.milipay.channel.config.CapacityRedisFacade redisFacade;

    public CapacityReservationServiceImpl(com.pay.milipay.channel.config.CapacityRedisFacade redisFacade) {
        this.redisFacade = redisFacade;
    }

    public boolean reserve(String sourceNo, long limitFen, long amountFen, long ttlSeconds) {
        if (amountFen <= 0) throw new IllegalArgumentException("amount must be positive");
        // 日额度 key 必须活到次日零点，否则 30 分钟后已成功交易也会被“释放”，限额失真。
        long midnight = java.time.LocalDate.now().plusDays(1)
                .atStartOfDay(java.time.ZoneId.systemDefault()).toEpochSecond();
        long expireAt = Math.max(java.time.Instant.now().plusSeconds(Math.max(1, ttlSeconds))
                .getEpochSecond(), midnight);
        Long result = redisFacade.reserve(key(sourceNo), limitFen, amountFen, expireAt);
        return result != null && result == 1L;
    }

    public long release(String sourceNo, long amountFen) {
        Long released = redisFacade.release(key(sourceNo), amountFen);
        return released == null ? 0L : released;
    }

    public boolean confirm(String sourceNo, long amountFen, String bizNo) {
        if (sourceNo == null || sourceNo.isBlank() || amountFen <= 0
                || bizNo == null || bizNo.isBlank()) {
            return false;
        }
        // 预占时已计入日额度，确认不再改 Redis；只保证数据库累计只执行一次。
        return redisFacade.confirmOnce("capacity:confirm:" + bizNo);
    }

    public String key(String sourceNo) {
        return "capacity:" + sourceNo + ":" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
    }

    /** 当日已用额度（分）；Redis 未启用/故障返回 0（M01）。 */
    public long usedToday(String sourceNo) {
        if (sourceNo == null || sourceNo.isBlank()) {
            return 0L;
        }
        Long used = redisFacade.used(key(sourceNo));
        return used == null ? 0L : used;
    }
}
