package com.pay.milipay.route.service;

import com.pay.milipay.contracts.config.PlatformConfigApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.route.mapper.RouteFailureStatMapper;
import com.pay.milipay.route.repository.DegradeSwitchRepository;
import com.pay.milipay.route.repository.Query;
import com.pay.milipay.route.repository.model.DegradeSwitchPO;
import com.pay.milipay.route.repository.model.RouteSourceActivityPO;
import com.pay.milipay.route.service.impl.RouteAdminServiceImpl;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-39 路由自动降级巡检（S02 / §8.4 自动降级）。
 *
 * <p>按<b>号源/渠道近 N 笔失败率</b>自动写 {@code degrade_switch}（复用
 * {@link RouteAdminServiceImpl#triggerDegrade} 既有写法，triggered_by=SYSTEM）：
 * 失败率 ≥ 阈值即写 SOURCE/CHANNEL 范围开关；同一范围已有未恢复开关不重复写。
 * 失败口径 = pay_order 业务状态 FAILED（CLOSED 是商户侧关单，不计失败）；
 * 样本量不足窗口一半时不动作（避免低流量下 2–3 笔误降级）。</p>
 *
 * <p>阈值/窗口走 sys_config 分层配置（ENV 默认，V106 种子，PlatformConfigApi 读取）：
 * {@code route.auto_degrade_fail_rate_bp}（基点，默认 3000 = 30%）、
 * {@code route.auto_degrade_window_count}（近 N 笔，默认 20）。
 * 配置契约未装配时跳过本轮并告警，不伪造动作。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
public class RouteAutoDegradeJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(RouteAutoDegradeJobExecutor.class);

    static final String KEY_FAIL_RATE_BP = "route.auto_degrade_fail_rate_bp";
    static final String KEY_WINDOW_COUNT = "route.auto_degrade_window_count";
    static final int DEFAULT_FAIL_RATE_BP = 3000;
    static final int DEFAULT_WINDOW_COUNT = 20;

    /** 阈值触发写开关的固定档位与开关编码（degrade_switch.level / switch_code）。 */
    static final String SWITCH_CODE = "AUTO_FAIL_RATE";
    static final String LEVEL = "L1";
    static final String TRIGGERED_BY = "SYSTEM";

    /** 发现活跃号源/渠道的扫描窗口；只用于圈定"最近有流量的对象"与分区裁剪。 */
    private static final java.time.Duration SCAN_WINDOW = java.time.Duration.ofMinutes(30);
    /** 失败率样本回溯窗口（"近 N 笔"在此时间界内取，保证分区裁剪）。 */
    private static final java.time.Duration SAMPLE_WINDOW = java.time.Duration.ofHours(24);

    private final RouteFailureStatMapper statMapper;
    private final DegradeSwitchRepository degradeMapper;
    private final RouteAdminService adminService;
    private final ObjectProvider<PlatformConfigApi> configProvider;

    public RouteAutoDegradeJobExecutor(RouteFailureStatMapper statMapper,
                                       DegradeSwitchRepository degradeMapper,
                                       RouteAdminService adminService,
                                       ObjectProvider<PlatformConfigApi> configProvider) {
        this.statMapper = statMapper;
        this.degradeMapper = degradeMapper;
        this.adminService = adminService;
        this.configProvider = configProvider;
    }

    @Override
    public String jobCode() {
        return "T-39";
    }

    @Override
    public Result execute(Integer shardNo) {
        PlatformConfigApi config = configProvider == null ? null : configProvider.getIfAvailable();
        if (config == null) {
            log.warn("route auto degrade skipped: platform config api not assembled");
            return new Result(true, 0, 0, "skipped: platform config api not assembled");
        }
        long thresholdBp = config.valueAsLong(KEY_FAIL_RATE_BP, null).orElse(DEFAULT_FAIL_RATE_BP);
        int window = (int) config.valueAsLong(KEY_WINDOW_COUNT, null).orElse(DEFAULT_WINDOW_COUNT);
        if (window <= 0) {
            window = DEFAULT_WINDOW_COUNT;
        }
        int minSamples = Math.max(1, window / 2);

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime sampleSince = now.minus(SAMPLE_WINDOW);
        int degraded = 0;
        int checked = 0;

        List<RouteSourceActivityPO> active = statMapper
                .selectActiveSources(now.minus(SCAN_WINDOW));
        for (RouteSourceActivityPO activity : active) {
            checked++;
            // 先号源、后渠道：号源触发已能止血，渠道级用于整渠道劣化的兜底
            if (maybeDegrade("SOURCE", activity.sourceId,
                    statMapper.selectLastStatusesBySource(activity.sourceId, sampleSince, window),
                    thresholdBp, minSamples, window)) {
                degraded++;
            }
            if (maybeDegrade("CHANNEL", activity.channelCode,
                    statMapper.selectLastStatusesByChannel(activity.channelCode, sampleSince, window),
                    thresholdBp, minSamples, window)) {
                degraded++;
            }
        }
        return new Result(true, checked, 0, "degraded=" + degraded);
    }

    /**
     * 失败率达标且无未恢复开关时写一条自动降级；样本不足 minSamples 不动作。
     *
     * @return 是否新写了开关
     */
    private boolean maybeDegrade(String scopeType, String scopeValue, List<String> statuses,
                                 long thresholdBp, int minSamples, int window) {
        if (scopeValue == null || scopeValue.isBlank() || statuses == null
                || statuses.size() < minSamples) {
            return false;
        }
        long failed = statuses.stream().filter("FAILED"::equals).count();
        long rateBp = failed * 10_000L / statuses.size();
        if (rateBp < thresholdBp) {
            return false;
        }
        if (hasActiveSwitch(scopeType, scopeValue)) {
            return false;
        }
        adminService.triggerDegrade(new com.pay.milipay.route.service.RouteAdminService.DegradeCommand(
                null, SWITCH_CODE, scopeType, scopeValue, LEVEL,
                "近 " + statuses.size() + " 笔失败率 " + rateBp / 100.0 + "%（阈值 "
                        + thresholdBp / 100.0 + "%，窗口 " + window + " 笔），自动降级",
                TRIGGERED_BY, 0));
        log.warn("route auto degrade triggered scope={}:{} failRateBp={} thresholdBp={}",
                scopeType, scopeValue, rateBp, thresholdBp);
        return true;
    }

    /** 同 scope 已有未恢复开关则不重复写（degrade_switch 恢复只置 recovered_at，不删历史）。 */
    private boolean hasActiveSwitch(String scopeType, String scopeValue) {
        List<DegradeSwitchPO> actives = degradeMapper.selectList(new Query<DegradeSwitchPO>()
                .isNull("recovered_at")
                .eq("scope_type", scopeType)
                .eq("scope_value", scopeValue));
        return actives != null && !actives.isEmpty();
    }
}
