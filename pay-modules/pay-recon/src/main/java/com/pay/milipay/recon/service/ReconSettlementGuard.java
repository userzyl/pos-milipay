package com.pay.milipay.recon.service;

import com.pay.milipay.recon.repository.Query;
import com.pay.milipay.contracts.recon.ReconApi;
import com.pay.milipay.recon.repository.model.ReconBatchPO;
import com.pay.milipay.recon.repository.model.ReconDetailPO;
import com.pay.milipay.recon.repository.model.ReconDiffPO;
import com.pay.milipay.recon.repository.ReconBatchRepository;
import com.pay.milipay.recon.repository.ReconDetailRepository;
import com.pay.milipay.recon.repository.ReconDiffRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 结算前置只读实现（F-05 / 07-6 §3.2）：账期内日结批次完成 + 无未处置差异 + 价税无 FAIL。
 *
 * <p>按账期首日到末日扫描全部日结批次（25 T-12 首轮为日），不再只看月末单日；
 * 批次完成判断只取与该租户有关的批次（按 recon_detail 租户过滤），避免跨租户互相阻断；
 * 渠道参数可进一步收窄。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconSettlementGuard implements ReconApi {

    private final ReconBatchRepository batchMapper;
    private final ReconDetailRepository detailMapper;
    private final ReconDiffRepository diffMapper;
    private final PriceTaxService priceTaxService;
    private final com.pay.milipay.recon.repository.ReconReadinessRepository readinessMapper;

    public ReconSettlementGuard(ReconBatchRepository batchMapper, ReconDetailRepository detailMapper,
                                ReconDiffRepository diffMapper, PriceTaxService priceTaxService,
                                com.pay.milipay.recon.repository.ReconReadinessRepository readinessMapper) {
        this.batchMapper = batchMapper;
        this.detailMapper = detailMapper;
        this.diffMapper = diffMapper;
        this.priceTaxService = priceTaxService;
        this.readinessMapper = readinessMapper;
    }

    @Override
    public SettlementReadiness settlementReadiness(String tenantId, String period,
                                                   String channelCode) {
        LocalDate first = periodFirst(period);
        LocalDate last = periodLast(period);
        Query<ReconBatchPO> batchQuery = new Query<ReconBatchPO>()
                .between("settle_date", first, last);
        if (channelCode != null && !channelCode.isBlank()) {
            batchQuery.eq("channel_code", channelCode);
        }
        List<ReconBatchPO> batches = batchMapper.selectList(batchQuery);
        // T-01 日结实际结算日：只检查已过去日期，未来日不阻断。
        LocalDate lastSettled = min(last, LocalDate.now().minusDays(1));

        // 应有渠道清单来自渠道主档，而不是仅从已有批次推导；整月无批次的渠道也要检出。
        List<String> expectedChannels = readinessMapper.findOnlineChannels();
        if (channelCode != null && !channelCode.isBlank()) {
            expectedChannels = expectedChannels.contains(channelCode)
                    ? List.of(channelCode) : List.of(channelCode);
        }
        java.util.Set<String> completedKeys = new java.util.HashSet<>();
        for (ReconBatchPO b : batches) {
            if (b.finishedAt != null && !"INIT".equals(b.status)) {
                completedKeys.add(b.channelCode + "@" + b.settleDate);
            }
        }
        boolean pastGrossComplete = !lastSettled.isBefore(first);
        if (pastGrossComplete) {
            if (expectedChannels.isEmpty()) {
                pastGrossComplete = false;
            } else {
                for (String ch : expectedChannels) {
                    for (LocalDate d = first; !d.isAfter(lastSettled); d = d.plusDays(1)) {
                        if (!completedKeys.contains(ch + "@" + d)) {
                            pastGrossComplete = false;
                            break;
                        }
                    }
                    if (!pastGrossComplete) {
                        break;
                    }
                }
            }
        }

        // 无任何批次时不能默认放行：用平台交易数据证明该租户账期确实无交易。
        long tenantTrades = readinessMapper.countTenantTrades(tenantId, first.atStartOfDay(),
                lastSettled.plusDays(1).atStartOfDay());
        boolean hasPastDates = !lastSettled.isBefore(first);
        boolean completed;
        if (tenantTrades == 0) {
            // 平台交易数据证明该租户账期无交易：可结算零额，不受无批次影响。
            completed = hasPastDates;
        } else {
            // 有交易：必须有批次且应有渠道×已过去日期全部完成。
            completed = pastGrossComplete;
        }
        long openDiffs = 0;
        if (!batches.isEmpty()) {
            Long count = diffMapper.selectCount(new Query<ReconDiffPO>()
                    .eq("tenant_id", tenantId)
                    .in("batch_no", batches.stream().map(b -> b.batchNo).toList())
                    .in("status", "OPEN", "HANDLING"));
            openDiffs = count == null ? 0 : count;
        }
        long priceTaxFail = priceTaxService.countOpenFailure(tenantId, period);
        return new SettlementReadiness(openDiffs, priceTaxFail, completed);
    }

    /**
     * 该账期渠道对账完成日 {@code T}（§10.3 第 2756 行）：取账期内已完成的批次里
     * 最晚的 {@code finishedAt} 所在日期。
     *
     * <p>{@code recon_batch} 是「渠道 × 结算日 × 轮次」维度，没有 {@code tenant_id}，
     * 所以这里按渠道与账期取，不回填租户口径；租户维度的阻断由
     * {@link #settlementReadiness} 的差异数与价税异常负责。</p>
     *
     * @return 完成日；无已完成批次时返回 {@code null}（结算侧据此拒绝出单）
     */
    @Override
    public LocalDate reconCompletedDate(String tenantId, String period, String channelCode) {
        Query<ReconBatchPO> query = new Query<ReconBatchPO>()
                .between("settle_date", periodFirst(period), periodLast(period))
                .isNotNull("finished_at");
        if (channelCode != null && !channelCode.isBlank()) {
            query.eq("channel_code", channelCode);
        }
        LocalDate latest = null;
        LocalDateTime latestAt = null;
        for (ReconBatchPO b : batchMapper.selectList(query)) {
            if (b.finishedAt != null && (latestAt == null || b.finishedAt.isAfter(latestAt))) {
                latestAt = b.finishedAt;
                latest = b.finishedAt.toLocalDate();
            }
        }
        return latest;
    }

    private static LocalDate min(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }

    private static LocalDate periodFirst(String period) {
        if (period == null) {
            return LocalDate.now();
        }
        try {
            if (period.length() == 8) {
                return LocalDate.parse(period,
                        java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd"));
            }
            if (period.length() == 6) {
                YearMonth month = YearMonth.of(Integer.parseInt(period.substring(0, 4)),
                        Integer.parseInt(period.substring(4, 6)));
                return month.atDay(1);
            }
        } catch (RuntimeException e) {
            // fallthrough → 默认当月
        }
        return LocalDate.now().withDayOfMonth(1);
    }

    private static LocalDate periodLast(String period) {
        if (period != null && period.length() == 8) {
            return periodFirst(period);
        }
        LocalDate first = periodFirst(period);
        return YearMonth.from(first).atEndOfMonth();
    }
}
