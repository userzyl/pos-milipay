package com.pay.milipay.recon.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.recon.repository.Query;
import com.pay.milipay.recon.repository.ReconBatchRepository;
import com.pay.milipay.recon.repository.ReconReadinessRepository;
import com.pay.milipay.recon.repository.model.ReconBatchPO;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * §11.1（第 2823 行）对账单回执 25 小时告警。
 *
 * <p>口径："渠道出账后 24 小时内必须完成首轮；超过 25 小时未完成必须告警。
 * 24h 是完成目标，25h 是告警阈值，<b>不得写成 24h 告警</b>。"</p>
 *
 * <p>计日起点（必须显式写明，否则实现会各写各的）：<b>账单出账时刻 = 结算日次日 00:00</b>
 * （渠道日结后出账）。于是首轮完成期限 = 出账 + 24h，告警阈值 = 出账 + 25h。</p>
 *
 * <p>不静默：告警经 {@link AlertApi} 落 {@code alert_record}；已存在同规则同对象未恢复告警时
 * 不重复上报，避免每 5 分钟刷一条把真正告警淹掉。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReceiptOverdueAlertService {

    private static final Logger log = LoggerFactory.getLogger(ReceiptOverdueAlertService.class);

    /** 规则码（告警台账按此检索）。 */
    public static final String RULE_CODE = "RECON_RECEIPT_25H";
    /** 首轮完成目标（小时）。 */
    public static final int FIRST_ROUND_HOURS = 24;
    /** 告警阈值（小时）；文档明确 25h 才是告警线。 */
    public static final int ALERT_THRESHOLD_HOURS = 25;

    private final ReconBatchRepository batchRepository;
    private final ReconReadinessRepository readinessRepository;
    private final ObjectProvider<AlertApi> alertProvider;

    public ReceiptOverdueAlertService(ReconBatchRepository batchRepository,
                                      ReconReadinessRepository readinessRepository,
                                      ObjectProvider<AlertApi> alertProvider) {
        this.batchRepository = batchRepository;
        this.readinessRepository = readinessRepository;
        this.alertProvider = alertProvider;
    }

    /** 账单出账时刻：结算日次日 00:00（口径见类注释）。 */
    public static LocalDateTime billIssuedAt(LocalDate settleDate) {
        return settleDate.plusDays(1).atStartOfDay();
    }

    /** 告警阈值时刻 = 出账 + 25h。 */
    public static LocalDateTime alertDeadline(LocalDate settleDate) {
        return billIssuedAt(settleDate).plusHours(ALERT_THRESHOLD_HOURS);
    }

    /**
     * 扫描逾期未完成首轮对账的（渠道 × 结算日）组合并上报告警。
     *
     * @param now          当前时刻
     * @param lookbackDays 回溯天数（只扫近期，避免历史欠账天天刷告警）
     * @return 本次新上报的告警
     */
    public List<AlertApi.Alert> scan(LocalDateTime now, int lookbackDays) {
        if (now == null || lookbackDays <= 0) {
            return List.of();
        }
        AlertApi alertApi = alertProvider == null ? null : alertProvider.getIfAvailable();
        if (alertApi == null) {
            // 治理域不可用时不伪造成功，只记日志由运维发现
            log.warn("alert api unavailable, recon receipt 25h alert skipped");
            return List.of();
        }
        LocalDate from = now.toLocalDate().minusDays(lookbackDays);
        LocalDate to = now.toLocalDate().minusDays(1);
        List<ReconBatchPO> batches = batchRepository.selectList(new Query<ReconBatchPO>()
                .between("settle_date", from, to));
        Set<String> finished = new HashSet<>();
        for (ReconBatchPO batch : batches) {
            if (batch.finishedAt != null) {
                finished.add(batch.channelCode + "@" + batch.settleDate);
            }
        }
        List<AlertApi.Alert> raised = new ArrayList<>();
        for (String channel : readinessRepository.findOnlineChannels()) {
            for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
                if (now.isBefore(alertDeadline(d))) {
                    continue;
                }
                if (finished.contains(channel + "@" + d)) {
                    continue;
                }
                String objectRef = channel + "@" + d;
                if (alertApi.existsOpen(RULE_CODE, objectRef)) {
                    continue;
                }
                raised.add(alertApi.raise(AlertApi.LEVEL_P1, RULE_CODE, objectRef));
            }
        }
        if (!raised.isEmpty()) {
            log.warn("recon receipt overdue alerts raised={}", raised.size());
        }
        return raised;
    }

    /** 进程内 5 分钟轮询（T-11～T-17 之外的告警巡检，生产可切 XXL-JOB）。 */
    @Scheduled(fixedDelayString = "${pay.recon.receipt-alert-ms:300000}")
    public void poll() {
        try {
            scan(LocalDateTime.now(), 3);
        } catch (RuntimeException e) {
            log.warn("recon receipt alert scan failed", e);
        }
    }
}
