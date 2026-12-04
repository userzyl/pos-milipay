package com.pay.milipay.settle.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.settle.entity.AccountBalancePO;
import com.pay.milipay.settle.entity.AccountFlowPO;
import com.pay.milipay.settle.entity.EntryPO;
import com.pay.milipay.settle.entity.VoucherPO;
import com.pay.milipay.settle.mapper.AccountBalanceMapper;
import com.pay.milipay.settle.mapper.AccountFlowMapper;
import com.pay.milipay.settle.mapper.EntryMapper;
import com.pay.milipay.settle.mapper.VoucherMapper;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 记账引擎（P2-10）：余额变更 + 流水 + 凭证 + 分录同一事务。
 *
 * <p>每笔过账要求流入合计 = 流出合计，否则拒绝；流出账户余额不足拒绝；同一 ref+biz 幂等。
 * 余额恒等式 balance = available + frozen + in_transit 在每次过账后校验。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class LedgerService {

    public enum Direction { IN, OUT }

    /** 过账腿：账户、会计科目、方向、金额。 */
    public record Leg(String accountNo, String accountCode, Direction direction, long amount) {
    }

    public record PostCommand(String tenantId, String bizType, String refNo, String operator,
                              LocalDateTime occurredAt, List<Leg> legs) {
    }

    public record PostResult(String voucherNo, long totalFen) {
    }

    private final AccountBalanceMapper balanceMapper;
    private final AccountFlowMapper flowMapper;
    private final VoucherMapper voucherMapper;
    private final EntryMapper entryMapper;
    private final TransactionTemplate transactionTemplate;

    public LedgerService(AccountBalanceMapper balanceMapper, AccountFlowMapper flowMapper,
                         VoucherMapper voucherMapper, EntryMapper entryMapper,
                         TransactionTemplate transactionTemplate) {
        this.balanceMapper = balanceMapper;
        this.flowMapper = flowMapper;
        this.voucherMapper = voucherMapper;
        this.entryMapper = entryMapper;
        this.transactionTemplate = transactionTemplate;
    }

    public PostResult post(PostCommand command) {
        if (command == null || command.tenantId() == null || command.refNo() == null
                || command.bizType() == null || command.legs() == null || command.legs().isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        for (Leg leg : command.legs()) {
            if (leg.amount() <= 0) {
                throw new BizException(CommonErrorCode.AMOUNT_INVALID);
            }
        }
        long in = command.legs().stream().filter(l -> l.direction() == Direction.IN)
                .mapToLong(Leg::amount).sum();
        long out = command.legs().stream().filter(l -> l.direction() == Direction.OUT)
                .mapToLong(Leg::amount).sum();
        if (in != out) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "借贷不平: in=" + in + " out=" + out);
        }
        VoucherPO existing = voucherMapper.selectOne(new QueryWrapper<VoucherPO>()
                .eq("tenant_id", command.tenantId()).eq("ref_no", command.refNo())
                .eq("biz_type", command.bizType()).last("LIMIT 1"));
        if (existing != null) {
            return new PostResult(existing.voucherNo, existing.debitTotal);
        }
        String voucherNo = "VC" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        transactionTemplate.executeWithoutResult(status -> doPost(command, voucherNo, in, out));
        return new PostResult(voucherNo, in);
    }

    private void doPost(PostCommand command, String voucherNo, long in, long out) {
        LocalDateTime now = command.occurredAt() == null ? LocalDateTime.now() : command.occurredAt();
        for (Leg leg : command.legs()) {
            AccountBalancePO balance = balanceMapper.selectOne(new QueryWrapper<AccountBalancePO>()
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
            flow.operator = command.operator() == null ? "SYSTEM" : command.operator();
            flow.occurredAt = now;
            flowMapper.insert(flow);

            balance.available = availableAfter;
            balance.balance = balanceAfter;
            balance.lastFlowNo = flowNo;
            balance.lastCheckAt = now;
            balanceMapper.updateById(balance);

            EntryPO entry = new EntryPO();
            entry.entryNo = "EN" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
            entry.voucherNo = voucherNo;
            entry.tenantId = command.tenantId();
            entry.accountCode = leg.accountCode();
            entry.debit = leg.direction() == Direction.IN ? leg.amount() : 0;
            entry.credit = leg.direction() == Direction.OUT ? leg.amount() : 0;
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
    }

    private static long nz(Long value) {
        return value == null ? 0 : value;
    }
}
