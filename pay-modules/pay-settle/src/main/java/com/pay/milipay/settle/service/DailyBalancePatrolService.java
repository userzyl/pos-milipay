package com.pay.milipay.settle.service;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.settle.repository.AccountFlowRepository;
import com.pay.milipay.settle.repository.DailyBalanceCheckRepository;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.Update;
import com.pay.milipay.settle.repository.model.AccountFlowPO;
import com.pay.milipay.settle.repository.model.DailyBalanceCheckPO;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * §10.1 每日余额巡检：按流水推演“期初 + 入账 − 出账 − 冻结 = 期末”。
 *
 * <p>不成立当日禁止生成结算单（{@link #assertSettlementDayHealthy}）。巡检只读流水、
 * 写巡检结果，不修改任何余额；余额修正必须走新增调整流水。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class DailyBalancePatrolService {

    private static final Logger log = LoggerFactory.getLogger(DailyBalancePatrolService.class);

    private final AccountFlowRepository flowRepository;
    private final DailyBalanceCheckRepository checkRepository;

    public DailyBalancePatrolService(AccountFlowRepository flowRepository,
                                     DailyBalanceCheckRepository checkRepository) {
        this.flowRepository = flowRepository;
        this.checkRepository = checkRepository;
    }

    /** 全量巡检某业务日（平台任务使用）；返回不平账户数。 */
    public int patrol(LocalDate date) {
        LocalDateTime from = date.atStartOfDay();
        LocalDateTime to = from.plusDays(1);
        List<AccountFlowPO> flows = flowRepository.selectList(new Query<AccountFlowPO>()
                .ge("occurred_at", from).lt("occurred_at", to)
                .orderByAsc("occurred_at", "id"));
        Map<String, List<AccountFlowPO>> grouped = new LinkedHashMap<>();
        for (AccountFlowPO flow : flows) {
            if (flow.tenantId == null || flow.accountNo == null) {
                continue;
            }
            grouped.computeIfAbsent(flow.tenantId + "|" + flow.accountNo, k -> new java.util.ArrayList<>())
                    .add(flow);
        }
        int unbalanced = 0;
        for (List<AccountFlowPO> accountFlows : grouped.values()) {
            DailyBalanceCheckPO po = check(date, accountFlows);
            upsert(po);
            if (po.balanced == null || po.balanced == 0) {
                unbalanced++;
            }
        }
        log.info("daily balance patrol date={} accounts={} unbalanced={}",
                date, grouped.size(), unbalanced);
        return unbalanced;
    }

    /** 指定租户巡检某业务日；返回不平账户数。 */
    public int patrol(String tenantId, LocalDate date) {
        if (tenantId == null || tenantId.isBlank()) {
            return patrol(date);
        }
        LocalDateTime from = date.atStartOfDay();
        LocalDateTime to = from.plusDays(1);
        List<AccountFlowPO> flows = flowRepository.selectList(new Query<AccountFlowPO>()
                .eq("tenant_id", tenantId)
                .ge("occurred_at", from).lt("occurred_at", to)
                .orderByAsc("occurred_at", "id"));
        Map<String, List<AccountFlowPO>> grouped = new LinkedHashMap<>();
        for (AccountFlowPO flow : flows) {
            if (flow.accountNo == null) {
                continue;
            }
            grouped.computeIfAbsent(flow.accountNo, k -> new java.util.ArrayList<>()).add(flow);
        }
        int unbalanced = 0;
        for (List<AccountFlowPO> accountFlows : grouped.values()) {
            DailyBalanceCheckPO po = check(date, accountFlows);
            upsert(po);
            if (po.balanced == null || po.balanced == 0) {
                unbalanced++;
            }
        }
        return unbalanced;
    }

    /**
     * 结算前置：账期内任一巡检日不平衡即禁止生成结算单。没有巡检记录时放行
     * （巡检任务尚未跑到不应当阻断日常出单，但当日一旦巡检失败必须阻断）。
     */
    public void assertSettlementDayHealthy(String tenantId, String period) {
        if (tenantId == null || tenantId.isBlank() || period == null || period.isBlank()) {
            return;
        }
        LocalDate start;
        LocalDate end;
        try {
            if (period.length() == 8) {
                start = LocalDate.parse(period,
                        java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd"));
                end = start;
            } else if (period.length() == 6) {
                java.time.YearMonth month = java.time.YearMonth.parse(period,
                        java.time.format.DateTimeFormatter.ofPattern("yyyyMM"));
                start = month.atDay(1);
                end = month.atEndOfMonth();
            } else {
                return;
            }
        } catch (RuntimeException e) {
            return;
        }
        Long failed = checkRepository.selectCount(new Query<DailyBalanceCheckPO>()
                .eq("tenant_id", tenantId)
                .ge("check_date", start)
                .le("check_date", end)
                .eq("balanced", 0));
        if (failed != null && failed > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "每日余额巡检不成立（期初+入账−出账−冻结≠期末），当日禁止结算");
        }
    }

    private DailyBalanceCheckPO check(LocalDate date, List<AccountFlowPO> flows) {
        AccountFlowPO first = flows.get(0);
        AccountFlowPO last = flows.get(flows.size() - 1);
        long opening = nz(first.availableBefore);
        long inflow = flows.stream().filter(f -> "IN".equalsIgnoreCase(f.direction))
                .mapToLong(f -> nz(f.amount)).sum();
        long outflow = flows.stream().filter(f -> "OUT".equalsIgnoreCase(f.direction))
                .mapToLong(f -> nz(f.amount)).sum();
        long frozenDelta = nz(last.frozenAfter) - nz(first.frozenBefore);
        long closing = nz(last.availableAfter);
        long expected = opening + inflow - outflow - frozenDelta;
        DailyBalanceCheckPO po = new DailyBalanceCheckPO();
        po.checkNo = "BC" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = first.tenantId;
        po.checkDate = date;
        po.accountNo = first.accountNo;
        po.openingFen = opening;
        po.inflowFen = inflow;
        po.outflowFen = outflow;
        po.frozenDeltaFen = frozenDelta;
        po.closingFen = closing;
        po.expectedClosingFen = expected;
        po.balanced = expected == closing ? 1 : 0;
        po.detail = po.balanced == 1 ? null
                : "closing=" + closing + " expected=" + expected + " opening=" + opening
                + " inflow=" + inflow + " outflow=" + outflow + " frozenDelta=" + frozenDelta;
        po.createdBy = "SCHEDULER";
        return po;
    }

    private void upsert(DailyBalanceCheckPO po) {
        DailyBalanceCheckPO existing = checkRepository.selectOne(new Query<DailyBalanceCheckPO>()
                .eq("tenant_id", po.tenantId).eq("check_date", po.checkDate)
                .eq("account_no", po.accountNo).last("LIMIT 1"));
        if (existing == null) {
            checkRepository.insert(po);
        } else {
            po.id = existing.id;
            po.version = existing.version;
            checkRepository.update(po, new Update<DailyBalanceCheckPO>()
                    .eq("id", existing.id).eq("tenant_id", existing.tenantId));
        }
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
