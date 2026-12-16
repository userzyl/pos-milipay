package com.pay.milipay.channel.service;

import com.pay.milipay.channel.repository.Query;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-31 号源健康刷新（§4.3）。
 *
 * <p>本轮按需求确认<b>不做评分</b>（§4.3 只给要素、没给公式）：执行器只做
 * 健康状况巡检与告警——成功率低于阈值、存在未知态订单即告警，不写 health_score。
 * 评分口径另立需求后再补。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class SourceHealthRefreshJobExecutor implements JobExecutor {

    /** 默认成功率阈值 80%（§4.3 预警阈值）；用基点整数避免浮点字段（架构规则）。 */
    private static final int SUCCESS_THRESHOLD_BP = 8000;
    private static final String RULE_SUCCESS_LOW = "SOURCE_SUCCESS_RATE_LOW";
    private static final String RULE_UNKNOWN_HIGH = "SOURCE_UNKNOWN_HIGH";
    private static final String RULE_NOT_READY = "SOURCE_NOT_READY";

    private final SourceRepository sourceRepository;
    private final SourceReadinessService readinessService;
    private final ObjectProvider<AlertApi> alertApiProvider;

    public SourceHealthRefreshJobExecutor(SourceRepository sourceRepository,
                                          SourceReadinessService readinessService,
                                          ObjectProvider<AlertApi> alertApiProvider) {
        this.sourceRepository = sourceRepository;
        this.readinessService = readinessService;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-31";
    }

    @Override
    public Result execute(Integer shardNo) {
        List<SourcePO> sources = sourceRepository.selectList(new Query<SourcePO>()
                .eq("status", "EFFECTIVE"));
        AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
        int alerted = 0;
        for (SourcePO source : sources) {
            if (alertApi == null) {
                break;
            }
            if (source.successRate != null
                    && source.successRate.multiply(BigDecimal.valueOf(10_000))
                            .compareTo(BigDecimal.valueOf(SUCCESS_THRESHOLD_BP)) < 0
                    && !alertApi.existsOpen(RULE_SUCCESS_LOW, source.sourceNo)) {
                alertApi.raise("P1", RULE_SUCCESS_LOW, source.sourceNo);
                alerted++;
            }
            if (source.unknownCnt != null && source.unknownCnt > 0
                    && !alertApi.existsOpen(RULE_UNKNOWN_HIGH, source.sourceNo)) {
                alertApi.raise("P1", RULE_UNKNOWN_HIGH, source.sourceNo);
                alerted++;
            }
        }
        // M01 / 裁决 19：缺权重/成本/凭证/能力位的号源必须在联调前暴露给运营
        for (SourceReadinessService.ReadinessIssue issue : readinessService.check()) {
            if (alertApi == null) {
                break;
            }
            if (!alertApi.existsOpen(RULE_NOT_READY, issue.sourceNo())) {
                alertApi.raise("P1", RULE_NOT_READY, issue.sourceNo());
                alerted++;
            }
        }
        return new Result(true, sources.size(), 0, "alerted=" + alerted);
    }
}
