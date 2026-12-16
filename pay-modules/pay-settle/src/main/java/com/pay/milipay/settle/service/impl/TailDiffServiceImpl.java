package com.pay.milipay.settle.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.settle.domain.enums.AccountCode;
import com.pay.milipay.settle.repository.EntryRepository;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.model.EntryPO;
import com.pay.milipay.settle.service.LedgerService;
import com.pay.milipay.settle.service.TailDiffService;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 尾差过渡科目（5901）服务实现：挂账/冲销凭证经 {@link LedgerService} 过账（借贷必平、
 * 幂等凭证 ref_no+biz_type），余额以 entry 累计（借−贷）为唯一口径；冲销后不为零即失败。
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class TailDiffServiceImpl implements TailDiffService {

    public static final String BIZ_TYPE = "TAIL_DIFF";
    public static final String TAIL_CODE = AccountCode.TAIL_DIFF.code();
    static final String BANK_CODE = AccountCode.BANK_DEPOSIT.code();
    static final String MERCHANT_PAYABLE_CODE = AccountCode.PAYABLE_MERCHANT_SETTLE.code();

    private final LedgerService ledgerService;
    private final EntryRepository entryMapper;

    public TailDiffServiceImpl(LedgerService ledgerService, EntryRepository entryMapper) {
        this.ledgerService = ledgerService;
        this.entryMapper = entryMapper;
    }

    @Override
    public long parkedBalance(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "尾差查询缺少租户");
        }
        List<EntryPO> entries = entryMapper.selectList(parkedEntryQuery(tenantId));
        return entries.stream().mapToLong(e -> nz(e.debit) - nz(e.credit)).sum();
    }

    @Override
    public LedgerService.PostResult park(String tenantId, String period, long amountFen, String reason) {
        if (tenantId == null || tenantId.isBlank() || period == null || period.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "尾差挂账缺少租户或业务日期");
        }
        if (amountFen <= 0) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID, "尾差挂账金额必须为正");
        }
        // 挂账：借 1001（资金已收、待分配），贷 5901（平台待分配尾差过渡）。
        List<LedgerService.Leg> legs = List.of(
                LedgerService.Leg.gl(BANK_CODE, LedgerService.Direction.IN, amountFen, LedgerService.EntrySide.DEBIT),
                LedgerService.Leg.gl(TAIL_CODE, LedgerService.Direction.OUT, amountFen, LedgerService.EntrySide.CREDIT));
        return ledgerService.post(new LedgerService.PostCommand(tenantId, BIZ_TYPE,
                ref(tenantId, period, "TAIL-PARK"), "SYSTEM", LocalDateTime.now(), legs,
                reason, null));
    }

    @Override
    public LedgerService.PostResult carryForward(String tenantId, String period) {
        if (tenantId == null || tenantId.isBlank() || period == null || period.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "尾差重分配缺少租户或业务日期");
        }
        long balance = parkedBalance(tenantId);
        if (balance == 0L) {
            return null;
        }
        long amount = Math.abs(balance);
        List<LedgerService.Leg> legs;
        if (balance < 0L) {
            // 贷方挂账（正常方向）：借 5901 冲回，贷 2001 重新分配到应付商户结算款。
            legs = List.of(
                    LedgerService.Leg.gl(TAIL_CODE, LedgerService.Direction.OUT, amount, LedgerService.EntrySide.DEBIT),
                    LedgerService.Leg.gl(MERCHANT_PAYABLE_CODE, LedgerService.Direction.IN, amount, LedgerService.EntrySide.CREDIT));
        } else {
            // 借方挂账（异常方向，反向冲回）。
            legs = List.of(
                    LedgerService.Leg.gl(TAIL_CODE, LedgerService.Direction.IN, amount, LedgerService.EntrySide.CREDIT),
                    LedgerService.Leg.gl(MERCHANT_PAYABLE_CODE, LedgerService.Direction.OUT, amount, LedgerService.EntrySide.DEBIT));
        }
        LedgerService.PostResult result = ledgerService.post(new LedgerService.PostCommand(tenantId, BIZ_TYPE,
                ref(tenantId, period, "TAIL-REV"), "SYSTEM", LocalDateTime.now(), legs,
                "TAIL_DIFF_CARRY_FORWARD", null));
        long after = parkedBalance(tenantId);
        if (after != 0L) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "尾差冲销后 5901 余额不为零（分配总额+尾差≠可分总额），不平即失败: balance=" + after);
        }
        return result;
    }

    static String ref(String tenantId, String period, String prefix) {
        return prefix + ":" + tenantId + ":" + period;
    }

    private Query<EntryPO> parkedEntryQuery(String tenantId) {
        return new Query<EntryPO>().eq("tenant_id", tenantId)
                .eq("biz_type", BIZ_TYPE).eq("account_code", TAIL_CODE);
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
