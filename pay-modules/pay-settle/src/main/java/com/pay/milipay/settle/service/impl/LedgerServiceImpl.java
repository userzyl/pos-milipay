package com.pay.milipay.settle.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.recon.AdjustOrderApi;
import com.pay.milipay.settle.domain.enums.AccountCode;
import com.pay.milipay.settle.repository.AccountBalanceRepository;
import com.pay.milipay.settle.repository.AccountFlowRepository;
import com.pay.milipay.settle.repository.EntryRepository;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.Update;
import com.pay.milipay.settle.repository.VoucherRepository;
import com.pay.milipay.settle.repository.model.AccountBalancePO;
import com.pay.milipay.settle.repository.model.AccountFlowPO;
import com.pay.milipay.settle.repository.model.EntryPO;
import com.pay.milipay.settle.repository.model.VoucherPO;
import com.pay.milipay.settle.service.LedgerService;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 记账服务实现：余额 + 流水 + 凭证 + 分录同事务落账，借贷必平；
 * 调账类凭证须先经对账中心复核（AdjustOrderApi.requireReviewed）且金额一致。
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class LedgerServiceImpl implements LedgerService {

    private final AccountBalanceRepository balanceMapper;
    private final AccountFlowRepository flowMapper;
    private final VoucherRepository voucherMapper;
    private final EntryRepository entryMapper;
    private final TransactionTemplate transactionTemplate;
    private final ObjectProvider<AdjustOrderApi> adjustOrderApiProvider;

    /** §15.6.1 调账过账日志；未装配/写失败降级，不阻断记账。 */
    @Autowired(required = false)
    private ObjectProvider<com.pay.milipay.contracts.govern.LogWriteApi> logWriteApiProvider;

    public LedgerServiceImpl(AccountBalanceRepository balanceMapper, AccountFlowRepository flowMapper,
                             VoucherRepository voucherMapper, EntryRepository entryMapper,
                             TransactionTemplate transactionTemplate,
                             ObjectProvider<AdjustOrderApi> adjustOrderApiProvider) {
        this.balanceMapper = balanceMapper;
        this.flowMapper = flowMapper;
        this.voucherMapper = voucherMapper;
        this.entryMapper = entryMapper;
        this.transactionTemplate = transactionTemplate;
        this.adjustOrderApiProvider = adjustOrderApiProvider;
    }

    @Override
    public PostResult post(PostCommand command) {
        if (command == null || command.tenantId() == null || command.refNo() == null
                || command.bizType() == null || command.legs() == null || command.legs().isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        for (Leg leg : command.legs()) {
            if (leg.amount() <= 0) {
                throw new BizException(CommonErrorCode.AMOUNT_INVALID);
            }
            if (AccountCode.isValid(leg.accountCode())) {
                continue;
            }
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "表外会计科目: " + leg.accountCode());
        }
        if ("ADJUST".equals(command.bizType())) {
            if (isBlank(command.reasonCode()) || isBlank(command.reviewer())) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "调账缺少原因码或复核人");
            }
            if (command.reviewer().equals(command.operator())) {
                throw new BizException(CommonErrorCode.NO_PERMISSION, "调账复核人不得为操作人本人");
            }
        }
        for (Leg leg : command.legs()) {
            if (leg.glOnly() || !isBlank(leg.accountNo())) {
                continue;
            }
            throw new BizException(CommonErrorCode.PARAM_MISSING, "资金腿缺少账户: " + leg.accountCode());
        }
        long in = sumEntrySide(command, EntrySide.DEBIT);
        long out = sumEntrySide(command, EntrySide.CREDIT);
        if (in != out) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "借贷不平: debit=" + in + " credit=" + out);
        }
        AdjustOrderApi adjustApi = null;
        if ("ADJUST".equals(command.bizType())) {
            adjustApi = adjustOrderApiProvider == null ? null : adjustOrderApiProvider.getIfAvailable();
            if (adjustApi == null) {
                throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "调账服务不可用，禁止手工过账");
            }
            AdjustOrderApi.AdjustSnapshot adjust = adjustApi.requireReviewed(command.refNo());
            if (adjust.amount() != in) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "调账金额与分录不一致: adjust=" + adjust.amount() + " voucher=" + in);
            }
        }
        VoucherPO existing = voucherMapper.selectOne(new Query<VoucherPO>()
                .eq("tenant_id", command.tenantId()).eq("ref_no", command.refNo())
                .eq("biz_type", command.bizType()).last("LIMIT 1"));
        if (existing != null) {
            return new PostResult(existing.voucherNo, existing.debitTotal);
        }
        String voucherNo = "VC" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        final AdjustOrderApi adjustApiForTx = adjustApi;
        transactionTemplate.executeWithoutResult(status -> doPost(command, voucherNo, in, out, adjustApiForTx));
        if (adjustApi != null) {
            opLog(command.tenantId(), command.operator(), "LEDGER_POST", command.refNo(),
                    "{\"voucherNo\":\"" + voucherNo + "\",\"refNo\":\"" + command.refNo()
                            + "\",\"amount\":" + in + ",\"bizType\":\"" + command.bizType()
                            + "\"}");
        }
        return new PostResult(voucherNo, in);
    }

    @Override
    public void assertBalanceIdentity(String tenantId) {
        List<AccountBalancePO> balances = balanceMapper.selectList(
                new Query<AccountBalancePO>().eq("tenant_id", tenantId));
        for (AccountBalancePO b : balances) {
            long expected = nz(b.available) + nz(b.frozen) + nz(b.inTransit);
            if (nz(b.balance) == expected) {
                continue;
            }
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "余额恒等式不成立: " + b.accountNo + " balance=" + b.balance
                            + " available+frozen+in_transit=" + expected);
        }
    }

    private void doPost(PostCommand command, String voucherNo, long in, long out, AdjustOrderApi adjustApi) {
        LocalDateTime now = command.occurredAt() == null ? LocalDateTime.now() : command.occurredAt();
        for (Leg leg : command.legs()) {
            if (!leg.glOnly()) {
                AccountBalancePO balance = balanceMapper.selectOne(new Query<AccountBalancePO>()
                        .eq("tenant_id", command.tenantId()).eq("account_no", leg.accountNo()).last("LIMIT 1"));
                if (balance == null) {
                    throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "账户余额不存在: " + leg.accountNo());
                }
                long availableBefore = nz(balance.available);
                long frozenBefore = nz(balance.frozen);
                long inTransitBefore = nz(balance.inTransit);
                long availableAfter = leg.direction() == Direction.IN
                        ? Math.addExact(availableBefore, leg.amount())
                        : availableBefore - leg.amount();
                if (availableAfter < 0) {
                    throw new BizException(CommonErrorCode.REFUND_EXCEED, "余额不足: " + leg.accountNo());
                }
                long balanceAfter = Math.addExact(Math.addExact(availableAfter, frozenBefore), inTransitBefore);
                String flowNo = "FL" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
                AccountFlowPO flow = new AccountFlowPO();
                flow.flowNo = flowNo;
                flow.accountNo = leg.accountNo();
                flow.tenantId = command.tenantId();
                flow.bizType = command.bizType();
                flow.direction = leg.direction().name();
                flow.amount = leg.amount();
                flow.availableBefore = availableBefore;
                flow.availableAfter = availableAfter;
                flow.frozenBefore = frozenBefore;
                flow.frozenAfter = frozenBefore;
                flow.inTransitBefore = inTransitBefore;
                flow.inTransitAfter = inTransitBefore;
                flow.refNo = command.refNo();
                flow.reasonCode = command.reasonCode();
                flow.operator = command.operator() == null ? "SYSTEM" : command.operator();
                flow.reviewer = command.reviewer();
                flow.occurredAt = now;
                flowMapper.insert(flow);
                balance.available = availableAfter;
                balance.balance = balanceAfter;
                balance.lastFlowNo = flowNo;
                balance.lastCheckAt = now;
                balanceMapper.update(balance, new Update<AccountBalancePO>().eq("id", balance.id).eq("tenant_id", balance.tenantId));
            }
            EntryPO entry = new EntryPO();
            entry.entryNo = "EN" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
            entry.voucherNo = voucherNo;
            entry.tenantId = command.tenantId();
            // F05：分录落商户维度；未指定归 PLATFORM_UNASSIGNED，结算时不计入任何商户。
            entry.mchNo = isBlank(command.mchNo()) ? "PLATFORM_UNASSIGNED" : command.mchNo();
            entry.accountCode = leg.accountCode();
            entry.bizType = command.bizType();
            entry.debit = leg.resolvedEntrySide() == EntrySide.DEBIT ? leg.amount() : 0L;
            entry.credit = leg.resolvedEntrySide() == EntrySide.CREDIT ? leg.amount() : 0L;
            entry.summary = command.bizType() + " " + command.refNo();
            entry.refNo = command.refNo();
            entry.occurredAt = now;
            entryMapper.insert(entry);
        }
        VoucherPO voucher = new VoucherPO();
        voucher.voucherNo = voucherNo;
        voucher.tenantId = command.tenantId();
        voucher.bizType = command.bizType();
        voucher.refNo = command.refNo();
        voucher.entryCnt = command.legs().size();
        voucher.debitTotal = in;
        voucher.creditTotal = out;
        voucher.balanced = in == out ? 1 : 0;
        voucher.period = now.format(DateTimeFormatter.ofPattern("yyyyMM"));
        voucher.postedAt = now;
        voucherMapper.insert(voucher);
        if (adjustApi != null) {
            adjustApi.markExecuted(command.refNo(), voucherNo);
        }
    }

    private static long sumEntrySide(PostCommand command, EntrySide side) {
        return command.legs().stream()
                .filter(l -> l.resolvedEntrySide() == side)
                .mapToLong(Leg::amount).sum();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** §15.6.1 调账/冲正资金操作日志：module=LEDGER，含调账单号、凭证号与金额。 */
    private void opLog(String tenantId, String operator, String action, String targetRef,
                       String afterJson) {
        if (logWriteApiProvider == null) {
            return;
        }
        com.pay.milipay.contracts.govern.LogWriteApi api = logWriteApiProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        try {
            api.appendOpLog(new com.pay.milipay.contracts.govern.LogWriteApi.OpLogEntry(
                    tenantId, operator == null || operator.isBlank() ? "SYSTEM" : operator,
                    "LEDGER", action, targetRef, null, afterJson,
                    com.pay.milipay.common.trace.TraceContext.traceId()));
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(LedgerServiceImpl.class)
                    .warn("ledger op log write failed action={} target={}", action, targetRef, e);
        }
    }
}
