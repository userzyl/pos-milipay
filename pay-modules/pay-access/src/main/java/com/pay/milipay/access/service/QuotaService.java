package com.pay.milipay.access.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.pay.milipay.access.entity.ApiQuotaPO;
import com.pay.milipay.access.entity.QuotaUsagePO;
import com.pay.milipay.access.mapper.ApiQuotaMapper;
import com.pay.milipay.access.mapper.QuotaUsageMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 开放 API 配额（02/12 §9，26 T-95/T-96）。
 *
 * <p>两类限制分开：QPS 用 Redis 秒级固定窗口（瞬时恢复）；日配额按 UTC+8 自然日聚合，
 * 与 `quota_usage.stat_date`、响应 `reset_at` 同源。未配置配额档的应用使用保守默认值，
 * 不能无限制放行。Redis 故障时 fail-closed（依赖故障），不跳过限流。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.access", name = "enabled", havingValue = "true")
public class QuotaService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");
    private static final DefaultRedisScript<Long> QPS_SCRIPT = new DefaultRedisScript<>(
            "local c = redis.call('INCR', KEYS[1]); "
                    + "if c == 1 then redis.call('EXPIRE', KEYS[1], 2) end; return c;", Long.class);

    private final StringRedisTemplate redisTemplate;
    private final ApiQuotaMapper quotaMapper;
    private final QuotaUsageMapper usageMapper;

    @Value("${pay.access.default-qps:50}")
    private int defaultQps;

    @Value("${pay.access.default-daily-limit:100000}")
    private int defaultDailyLimit;

    public QuotaService(StringRedisTemplate redisTemplate, ApiQuotaMapper quotaMapper,
                        QuotaUsageMapper usageMapper) {
        this.redisTemplate = redisTemplate;
        this.quotaMapper = quotaMapper;
        this.usageMapper = usageMapper;
    }

    /**
     * 判定结果。allowed=false 时由调用方返回 429，并带上 reset 与 retry 提示。
     */
    public record QuotaDecision(boolean allowed, String quotaType, int limit, int used,
                                long resetEpochSec, String resetAtIso, long retryAfterSec) {
    }

    /**
     * 消费一次配额。
     *
     * @param tenantId 租户
     * @param appId    应用
     * @return 允许/拒绝及限额信息
     */
    @Transactional
    public QuotaDecision consume(String tenantId, String appId) {
        ApiQuotaPO quota = quotaMapper.selectOne(new QueryWrapper<ApiQuotaPO>()
                .eq("app_id", appId).last("LIMIT 1"));
        int qps = quota == null || quota.qps == null ? defaultQps : quota.qps;
        int dailyLimit = quota == null || quota.dailyLimit == null ? defaultDailyLimit : quota.dailyLimit;
        int burst = quota == null || quota.burst == null ? 0 : quota.burst;
        if (quota != null && "SUSPENDED".equalsIgnoreCase(quota.status)) {
            return new QuotaDecision(false, "SUSPENDED", dailyLimit, dailyLimit,
                    LocalDate.now(ZONE).plusDays(1).atStartOfDay(ZONE).toEpochSecond(),
                    LocalDate.now(ZONE).plusDays(1).atStartOfDay(ZONE).format(ISO), 3600);
        }

        long second = Instant.now().getEpochSecond();
        Long count;
        try {
            count = redisTemplate.execute(QPS_SCRIPT,
                    List.of("pay:quota:qps:" + appId + ":" + second),
                    "1");
        } catch (RuntimeException e) {
            // Redis 不可用时限流无法判定，宁可拒绝也不放行
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "限流依赖不可用");
        }
        int qpsLimit = qps + burst;
        if (count != null && count > qpsLimit) {
            return new QuotaDecision(false, "QPS", qpsLimit, count.intValue(),
                    second + 1, Instant.ofEpochSecond(second + 1).atZone(ZONE).format(ISO), 1);
        }

        LocalDate today = LocalDate.now(ZONE);
        QuotaUsagePO usage = usageMapper.lock(appId, today);
        if (usage == null) {
            QuotaUsagePO created = new QuotaUsagePO();
            created.usageNo = "QU" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
            created.appId = appId;
            created.tenantId = tenantId;
            created.statDate = today;
            created.used = 1;
            created.overLimitCnt = 0;
            usageMapper.insert(created);
            usage = created;
        } else if (usage.used != null && usage.used >= dailyLimit) {
            usageMapper.update(null, new UpdateWrapper<QuotaUsagePO>()
                    .eq("id", usage.id)
                    .setSql("over_limit_cnt = over_limit_cnt + 1"));
            OffsetDateTime reset = today.plusDays(1).atStartOfDay(ZONE).toOffsetDateTime();
            return new QuotaDecision(false, "DAILY", dailyLimit, usage.used,
                    reset.toEpochSecond(), reset.format(ISO),
                    Math.max(1, reset.toEpochSecond() - Instant.now().getEpochSecond()));
        } else {
            usageMapper.update(null, new UpdateWrapper<QuotaUsagePO>()
                    .eq("id", usage.id)
                    .setSql("used = used + 1"));
            usage.used = (usage.used == null ? 0 : usage.used) + 1;
        }
        OffsetDateTime reset = today.plusDays(1).atStartOfDay(ZONE).toOffsetDateTime();
        return new QuotaDecision(true, "OK", dailyLimit, usage.used,
                reset.toEpochSecond(), reset.format(ISO), 0);
    }
}
