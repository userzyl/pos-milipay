package com.pay.milipay.settle.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.settle.AccountFreezeApi;
import com.pay.milipay.settle.repository.AccountBalanceRepository;
import com.pay.milipay.settle.repository.AccountFlowRepository;
import com.pay.milipay.settle.repository.AccountRepository;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.Update;
import com.pay.milipay.settle.repository.VoucherRepository;
import com.pay.milipay.settle.repository.model.AccountBalancePO;
import com.pay.milipay.settle.repository.model.AccountFlowPO;
import com.pay.milipay.settle.repository.model.AccountPO;
import com.pay.milipay.settle.repository.model.VoucherPO;
import com.pay.milipay.settle.service.AccountFreezeService;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 账务冻结服务实现：商户余额三段式（available / frozen / in_transit）迁移，
 * 余额恒等式 balance = available + frozen + in_transit 始终成立，且余额变更与流水同事务。
 *
 * <p>同时实现 {@link AccountFreezeApi} 供退款/划付链路跨模块调用，
 * {@code paymentPosted} 以 PAY_IN 凭证判定支付是否已入账。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class AccountFreezeServiceImpl implements AccountFreezeService, AccountFreezeApi {

    private final AccountRepository accountMapper;
    private final AccountBalanceRepository balanceMapper;
    private final AccountFlowRepository flowMapper;
    private final VoucherRepository voucherMapper;
    private final TransactionTemplate transactionTemplate;

    public AccountFreezeServiceImpl(AccountRepository accountMapper, AccountBalanceRepository balanceMapper,
                                    AccountFlowRepository flowMapper, VoucherRepository voucherMapper,
                                    TransactionTemplate transactionTemplate) {
        this.accountMapper = accountMapper;
        this.balanceMapper = balanceMapper;
        this.flowMapper = flowMapper;
        this.voucherMapper = voucherMapper;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public Optional<Boolean> paymentPosted(String tenantId, String payNo) {
        if (tenantId == null || tenantId.isBlank() || payNo == null || payNo.isBlank()) {
            return Optional.of(false);
        }
        VoucherPO voucher = voucherMapper.selectOne(new Query<VoucherPO>()
                .eq("tenant_id", tenantId).eq("ref_no", payNo).eq("biz_type", "PAY_IN").last("LIMIT 1"));
        return Optional.of(voucher != null);
    }

    @Override
    public String freeze(String tenantId, String mchNo, long amountFen, String refNo) {
        // V105（§10.1：冻结必须有到期时间，不允许无期限冻结）：未显式给到期时刻的调用方
        // （退款域、结算生成）按默认期限冻结，到期由 T-FREEZE-EXPIRE 巡检解冻。
        return freeze(tenantId, mchNo, amountFen, refNo, defaultFreezeExpiresAt());
    }

    @Override
    public String freeze(String tenantId, String mchNo, long amountFen, String refNo, LocalDateTime expiresAt) {
        return move(tenantId, mchNo, amountFen, refNo, "REFUND_FREEZE", true, expiresAt);
    }

    @Override
    public String release(String tenantId, String mchNo, long amountFen, String refNo) {
        return move(tenantId, mchNo, amountFen, refNo, "REFUND_RELEASE", false, null);
    }

    @Override
    public String settle(String tenantId, String mchNo, long amountFen, String refNo) {
        String flowNo = "FL" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        transactionTemplate.executeWithoutResult(status -> {
            AccountBalancePO b = requireBalance(tenantId, mchNo);
            long frozen = nz(b.frozen);
            if (frozen < amountFen) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "冻结余额不足");
            }
            long availBefore = nz(b.available);
            b.frozen = frozen - amountFen;
            b.balance = nz(b.available) + b.frozen + nz(b.inTransit);
            balanceMapper.update(b, new Update<AccountBalancePO>().eq("id", b.id).eq("tenant_id", b.tenantId));
            insertFlow(b, tenantId, flowNo, "REFUND_SETTLE", "OUT", amountFen, refNo,
                    availBefore, nz(b.available), frozen, b.frozen, nz(b.inTransit), nz(b.inTransit));
        });
        return flowNo;
    }

    @Override
    public String inTransit(String tenantId, String mchNo, long amountFen, String refNo) {
        if (amountFen <= 0) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID);
        }
        String flowNo = "FL" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        transactionTemplate.executeWithoutResult(status -> {
            AccountBalancePO b = requireBalance(tenantId, mchNo);
            long available = nz(b.available);
            if (available < amountFen) {
                throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED, "可用余额不足，无法划付");
            }
            long inTransitBefore = nz(b.inTransit);
            b.available = available - amountFen;
            b.inTransit = inTransitBefore + amountFen;
            b.balance = nz(b.available) + nz(b.frozen) + nz(b.inTransit);
            balanceMapper.update(b, new Update<AccountBalancePO>().eq("id", b.id).eq("tenant_id", b.tenantId));
            insertFlow(b, tenantId, flowNo, "PAYOUT_IN_TRANSIT", "OUT", amountFen, refNo,
                    available, nz(b.available), nz(b.frozen), nz(b.frozen),
                    inTransitBefore, nz(b.inTransit));
        });
        return flowNo;
    }

    @Override
    public String payoutFromFrozen(String tenantId, String mchNo, long amountFen, String refNo) {
        if (amountFen <= 0) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID);
        }
        String flowNo = "FL" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        transactionTemplate.executeWithoutResult(status -> {
            AccountBalancePO b = requireBalance(tenantId, mchNo);
            long frozen = nz(b.frozen);
            if (frozen < amountFen) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "冻结余额不足，禁止划付");
            }
            long transitBefore = nz(b.inTransit);
            b.frozen = frozen - amountFen;
            b.inTransit = transitBefore + amountFen;
            b.balance = nz(b.available) + nz(b.frozen) + nz(b.inTransit);
            balanceMapper.update(b, new Update<AccountBalancePO>().eq("id", b.id).eq("tenant_id", b.tenantId));
            insertFlow(b, tenantId, flowNo, "PAYOUT_FROM_FROZEN", "OUT", amountFen, refNo,
                    nz(b.available), nz(b.available), frozen, nz(b.frozen),
                    transitBefore, nz(b.inTransit));
        });
        return flowNo;
    }

    @Override
    public String settleInTransit(String tenantId, String mchNo, long amountFen, String refNo) {
        return transitMove(tenantId, mchNo, amountFen, refNo, "PAYOUT_PAID", "SETTLE");
    }

    @Override
    public String releaseInTransit(String tenantId, String mchNo, long amountFen, String refNo) {
        return transitMove(tenantId, mchNo, amountFen, refNo, "PAYOUT_FAILED", "RELEASE");
    }

    @Override
    public String refreezeInTransit(String tenantId, String mchNo, long amountFen, String refNo) {
        return transitMove(tenantId, mchNo, amountFen, refNo, "PAYOUT_FAILED_REFREEZE", "REFREEZE");
    }

    @Override
    public String withdrawInTransit(String tenantId, String mchNo, long amountFen, String refNo) {
        return transitMove(tenantId, mchNo, amountFen, refNo, "WITHDRAW_IN_TRANSIT", "OUT");
    }

    @Override
    public String withdrawPaid(String tenantId, String mchNo, long amountFen, String refNo) {
        return transitMove(tenantId, mchNo, amountFen, refNo, "WITHDRAW_PAID", "SETTLE");
    }

    @Override
    public String withdrawFailedRelease(String tenantId, String mchNo, long amountFen, String refNo) {
        return transitMove(tenantId, mchNo, amountFen, refNo, "WITHDRAW_FAILED", "RELEASE");
    }

    private String transitMove(String tenantId, String mchNo, long amountFen, String refNo,
                               String bizType, String action) {
        if (amountFen <= 0) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID);
        }
        String flowNo = "FL" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        transactionTemplate.executeWithoutResult(status -> {
            AccountBalancePO b = requireBalance(tenantId, mchNo);
            long transit = nz(b.inTransit);
            if (transit < amountFen) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "在途余额不足");
            }
            long availableBefore = nz(b.available);
            long frozenBefore = nz(b.frozen);
            b.inTransit = transit - amountFen;
            if ("RELEASE".equals(action)) {
                b.available = availableBefore + amountFen;
            } else if ("REFREEZE".equals(action)) {
                b.frozen = frozenBefore + amountFen;
            }
            b.balance = nz(b.available) + nz(b.frozen) + nz(b.inTransit);
            balanceMapper.update(b, new Update<AccountBalancePO>().eq("id", b.id).eq("tenant_id", b.tenantId));
            insertFlow(b, tenantId, flowNo, bizType,
                    "REFREEZE".equals(action) || "RELEASE".equals(action) ? "IN" : "OUT",
                    amountFen, refNo, availableBefore, nz(b.available), frozenBefore, nz(b.frozen),
                    transit, nz(b.inTransit));
        });
        return flowNo;
    }

    private String move(String tenantId, String mchNo, long amountFen, String refNo,
                        String bizType, boolean freeze, LocalDateTime freezeExpiresAt) {
        if (amountFen <= 0) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID);
        }
        String flowNo = "FL" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        transactionTemplate.executeWithoutResult(status -> {
            AccountBalancePO b = requireBalance(tenantId, mchNo);
            long availBefore = nz(b.available);
            long frozenBefore = nz(b.frozen);
            if (freeze) {
                if (availBefore < amountFen) {
                    throw new BizException(CommonErrorCode.REFUND_EXCEED, "可用余额不足，无法冻结");
                }
                b.available = availBefore - amountFen;
                b.frozen = frozenBefore + amountFen;
            } else {
                if (frozenBefore < amountFen) {
                    throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "冻结余额不足");
                }
                b.frozen = frozenBefore - amountFen;
                b.available = availBefore + amountFen;
            }
            b.balance = nz(b.available) + nz(b.frozen) + nz(b.inTransit);
            balanceMapper.update(b, new Update<AccountBalancePO>().eq("id", b.id).eq("tenant_id", b.tenantId));
            insertFlow(b, tenantId, flowNo, bizType, freeze ? "OUT" : "IN", amountFen, refNo,
                    availBefore, nz(b.available), frozenBefore, nz(b.frozen),
                    nz(b.inTransit), nz(b.inTransit), freeze ? freezeExpiresAt : null);
        });
        return flowNo;
    }

    private AccountBalancePO requireBalance(String tenantId, String mchNo) {
        AccountPO account = accountMapper.selectOne(new Query<AccountPO>()
                .eq("tenant_id", tenantId).eq("account_type", "MCH").eq("owner_no", mchNo).last("LIMIT 1"));
        if (account == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "商户账户未开通: " + mchNo);
        }
        AccountBalancePO b = balanceMapper.selectOne(new Query<AccountBalancePO>()
                .eq("tenant_id", tenantId).eq("account_no", account.accountNo).orderByAsc("id").last("FOR UPDATE"));
        if (b == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "账户余额不存在: " + account.accountNo);
        }
        return b;
    }

    private void insertFlow(AccountBalancePO b, String tenantId, String flowNo, String bizType,
                            String direction, long amount, String refNo,
                            long availBefore, long availAfter,
                            long frozenBefore, long frozenAfter,
                            long transitBefore, long transitAfter) {
        insertFlow(b, tenantId, flowNo, bizType, direction, amount, refNo,
                availBefore, availAfter, frozenBefore, frozenAfter, transitBefore, transitAfter, null);
    }

    private void insertFlow(AccountBalancePO b, String tenantId, String flowNo, String bizType,
                            String direction, long amount, String refNo,
                            long availBefore, long availAfter,
                            long frozenBefore, long frozenAfter,
                            long transitBefore, long transitAfter, LocalDateTime freezeExpiresAt) {
        AccountFlowPO flow = new AccountFlowPO();
        flow.flowNo = flowNo;
        flow.accountNo = b.accountNo;
        flow.tenantId = tenantId;
        flow.bizType = bizType;
        flow.direction = direction;
        flow.amount = amount;
        flow.availableBefore = availBefore;
        flow.availableAfter = availAfter;
        flow.frozenBefore = frozenBefore;
        flow.frozenAfter = frozenAfter;
        flow.inTransitBefore = transitBefore;
        flow.inTransitAfter = transitAfter;
        flow.refNo = refNo;
        flow.operator = "SYSTEM";
        flow.occurredAt = LocalDateTime.now();
        // V105（§10.1）：冻结类流水落到期时刻；其余流水为空。
        flow.freezeExpiresAt = freezeExpiresAt;
        flowMapper.insert(flow);
    }

    /** 默认冻结期限（天）：§10.1 冻结必须有到期时间；未显式指定时按本值落 freeze_expires_at。 */
    @org.springframework.beans.factory.annotation.Value("${pay.settle.freeze-expire-days:7}")
    private int freezeExpireDays = 7;

    private LocalDateTime defaultFreezeExpiresAt() {
        return LocalDateTime.now().plusDays(Math.max(1, freezeExpireDays));
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
