package com.pay.milipay.settle.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.settle.AccountFreezeApi;
import com.pay.milipay.settle.repository.AccountBalanceRepository;
import com.pay.milipay.settle.repository.AccountRepository;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.Update;
import com.pay.milipay.settle.repository.WithdrawOrderRepository;
import com.pay.milipay.settle.repository.model.AccountBalancePO;
import com.pay.milipay.settle.repository.model.AccountPO;
import com.pay.milipay.settle.repository.model.WithdrawOrderPO;
import com.pay.milipay.settle.service.WithdrawService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 提现服务实现（V105 / §10.4）：申请校验可提现余额（available，不含冻结与在途）；
 * 双人复核纪律与划付一致（不同人、非申请人、不同角色组）；划付/回执走 AccountFreezeApi
 * 的 WITHDRAW_* 三段式并与状态更新同事务；失败重试 3 次转人工（复用划付口径）。
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class WithdrawServiceImpl implements WithdrawService {

    private static final Logger log = LoggerFactory.getLogger(WithdrawServiceImpl.class);

    /** 重试耗尽告警规则码（幂等键一半，对象为 withdrawNo）。 */
    public static final String RULE_RETRY_EXHAUSTED = "WITHDRAW_RETRY_EXHAUSTED";

    /** §10.3 同口径：失败重试 3 次转人工。 */
    public static final int MAX_RETRY = 3;

    private final WithdrawOrderRepository withdrawMapper;
    private final AccountRepository accountMapper;
    private final AccountBalanceRepository balanceMapper;
    private final ObjectProvider<AccountFreezeApi> freezeApiProvider;
    private final TransactionTemplate transactionTemplate;

    @Autowired(required = false)
    private ObjectProvider<AlertApi> alertApiProvider;

    public WithdrawServiceImpl(WithdrawOrderRepository withdrawMapper, AccountRepository accountMapper,
                               AccountBalanceRepository balanceMapper,
                               ObjectProvider<AccountFreezeApi> freezeApiProvider,
                               TransactionTemplate transactionTemplate) {
        this.withdrawMapper = withdrawMapper;
        this.accountMapper = accountMapper;
        this.balanceMapper = balanceMapper;
        this.freezeApiProvider = freezeApiProvider;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public WithdrawOrderPO create(String tenantId, String mchNo, long amountFen, String accountNo, String appliedBy) {
        if (tenantId == null || tenantId.isBlank() || mchNo == null || mchNo.isBlank()
                || accountNo == null || accountNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "提现申请缺少租户/商户/账户");
        }
        if (amountFen <= 0) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID);
        }
        // §10.4：只能提可提现余额，不可提冻结与在途 → 校验 available。
        AccountPO account = accountMapper.selectOne(new Query<AccountPO>()
                .eq("tenant_id", tenantId).eq("account_type", "MCH")
                .eq("owner_no", mchNo).last("LIMIT 1"));
        if (account == null || !account.accountNo.equals(accountNo)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "提现账户与商户账户不一致");
        }
        AccountBalancePO balance = balanceMapper.selectOne(new Query<AccountBalancePO>()
                .eq("tenant_id", tenantId).eq("account_no", accountNo).orderByAsc("id").last("LIMIT 1"));
        if (balance == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "账户余额不存在: " + accountNo);
        }
        long available = balance.available == null ? 0L : balance.available;
        if (available < amountFen) {
            throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED,
                    "可提现余额不足: available=" + available + " amount=" + amountFen);
        }
        WithdrawOrderPO po = new WithdrawOrderPO();
        po.withdrawNo = "WD" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.mchNo = mchNo;
        po.accountNo = accountNo;
        po.amount = amountFen;
        po.createdBy = appliedBy == null ? "SYSTEM" : appliedBy;
        po.status = "DRAFT";
        withdrawMapper.insert(po);
        return po;
    }

    @Override
    public WithdrawOrderPO review(String tenantId, String withdrawNo, String reviewer1, String reviewer2,
                                  String reviewer1Role, String reviewer2Role) {
        WithdrawOrderPO po = require(tenantId, withdrawNo);
        if (!"DRAFT".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        String appliedBy = po.createdBy;
        if (appliedBy == null || appliedBy.isBlank()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "提现单缺少申请人，禁止复核");
        }
        if (reviewer1 == null || reviewer2 == null || reviewer1.isBlank() || reviewer2.isBlank()
                || reviewer1.equalsIgnoreCase(reviewer2) || reviewer1.equals(appliedBy) || reviewer2.equals(appliedBy)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "提现必须双人复核且不得同人");
        }
        if (reviewer1Role == null || reviewer1Role.isBlank() || reviewer2Role == null || reviewer2Role.isBlank()
                || reviewer1Role.equalsIgnoreCase(reviewer2Role)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "复核人必须属于不同角色组");
        }
        requireAvailableEnough(po);
        po.reviewer1 = reviewer1;
        po.reviewer2 = reviewer2;
        po.status = "REVIEWED";
        withdrawMapper.update(po, new Update<WithdrawOrderPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        return po;
    }

    @Override
    public WithdrawOrderPO submit(String tenantId, String withdrawNo) {
        WithdrawOrderPO po = require(tenantId, withdrawNo);
        if (!"REVIEWED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        AccountFreezeApi freeze = freezeApiProvider == null ? null : freezeApiProvider.getIfAvailable();
        if (freeze == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "账务服务不可用，禁止提交提现");
        }
        long amount = po.amount == null ? 0L : po.amount;
        runInTx(() -> {
            freeze.withdrawInTransit(tenantId, po.mchNo, amount, po.withdrawNo);
            po.status = "SUBMITTED";
            po.submittedAt = LocalDateTime.now();
            withdrawMapper.update(po, new Update<WithdrawOrderPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        });
        return po;
    }

    @Override
    public WithdrawOrderPO markPaid(String tenantId, String withdrawNo) {
        WithdrawOrderPO po = require(tenantId, withdrawNo);
        if (!"SUBMITTED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        AccountFreezeApi freeze = freezeApiProvider == null ? null : freezeApiProvider.getIfAvailable();
        if (freeze == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "账务服务不可用，禁止回执提现到账");
        }
        long amount = po.amount == null ? 0L : po.amount;
        runInTx(() -> {
            freeze.withdrawPaid(tenantId, po.mchNo, amount, po.withdrawNo);
            po.status = "PAID";
            po.paidAt = LocalDateTime.now();
            withdrawMapper.update(po, new Update<WithdrawOrderPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        });
        return po;
    }

    @Override
    public WithdrawOrderPO markFailed(String tenantId, String withdrawNo, String reason) {
        WithdrawOrderPO po = require(tenantId, withdrawNo);
        if (!"SUBMITTED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        AccountFreezeApi freeze = freezeApiProvider == null ? null : freezeApiProvider.getIfAvailable();
        if (freeze == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "账务服务不可用，禁止回执提现失败");
        }
        long amount = po.amount == null ? 0L : po.amount;
        int failCount = (po.failCount == null ? 0 : po.failCount) + 1;
        boolean manual = failCount >= MAX_RETRY;
        runInTx(() -> {
            // 提现失败：in_transit 退回 available（可提现余额恢复，与划付退 frozen 的口径不同）。
            freeze.withdrawFailedRelease(tenantId, po.mchNo, amount, po.withdrawNo);
            po.failCount = failCount;
            po.failReason = reason;
            po.status = manual ? "REJECTED" : "REVIEWED";
            if (manual) {
                po.manualRequired = 1;
            }
            withdrawMapper.update(po, new Update<WithdrawOrderPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        });
        if (manual) {
            raiseRetryExhaustedAlert(po);
        }
        return po;
    }

    @Override
    public List<WithdrawOrderPO> list(String tenantId) {
        Query<WithdrawOrderPO> q = new Query<WithdrawOrderPO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) {
            q.eq("tenant_id", tenantId);
        }
        return withdrawMapper.selectList(q);
    }

    @Override
    public WithdrawOrderPO require(String tenantId, String withdrawNo) {
        WithdrawOrderPO po = withdrawMapper.selectOne(new Query<WithdrawOrderPO>()
                .eq("tenant_id", tenantId).eq("withdraw_no", withdrawNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }

    private void requireAvailableEnough(WithdrawOrderPO po) {
        AccountBalancePO balance = balanceMapper.selectOne(new Query<AccountBalancePO>()
                .eq("tenant_id", po.tenantId).eq("account_no", po.accountNo).orderByAsc("id").last("LIMIT 1"));
        long available = balance == null || balance.available == null ? 0L : balance.available;
        long amount = po.amount == null ? 0L : po.amount;
        if (available < amount) {
            throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED,
                    "可提现余额不足: available=" + available + " amount=" + amount);
        }
    }

    private void raiseRetryExhaustedAlert(WithdrawOrderPO po) {
        AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
        if (alertApi == null) {
            log.warn("alert api unavailable, withdraw retry exhausted alert skipped, withdrawNo={}", po.withdrawNo);
            return;
        }
        if (alertApi.existsOpen(RULE_RETRY_EXHAUSTED, po.withdrawNo)) {
            return;
        }
        AlertApi.Alert alert = alertApi.raise(AlertApi.LEVEL_P1, RULE_RETRY_EXHAUSTED, po.withdrawNo);
        log.warn("withdraw retry exhausted alert raised, alertNo={}, withdrawNo={}", alert.alertNo(), po.withdrawNo);
    }

    private void runInTx(Runnable action) {
        if (transactionTemplate != null) {
            transactionTemplate.executeWithoutResult(status -> action.run());
        } else {
            action.run();
        }
    }
}
