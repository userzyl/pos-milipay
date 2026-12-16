package com.pay.milipay.settle.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.settle.repository.AccountBalanceRepository;
import com.pay.milipay.settle.repository.AccountRepository;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.model.AccountBalancePO;
import com.pay.milipay.settle.repository.model.AccountPO;
import com.pay.milipay.settle.service.MerchantAccountService;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 商户账户开户实现：account + account_balance 同一事务，余额初值全零。
 *
 * <p>幂等口径：同一 tenant_id + account_type=MCH + owner_no 只允许一条主档。
 * 并发下由调用方事务串行化（同一商户单线程消费）；重复调用返回既有账户号。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class MerchantAccountServiceImpl implements MerchantAccountService {

    private static final String ACCOUNT_TYPE_MCH = "MCH";
    private static final String CURRENCY_CNY = "CNY";

    private final AccountRepository accountMapper;
    private final AccountBalanceRepository balanceMapper;
    private final TransactionTemplate transactionTemplate;

    public MerchantAccountServiceImpl(AccountRepository accountMapper, AccountBalanceRepository balanceMapper,
                                      TransactionTemplate transactionTemplate) {
        this.accountMapper = accountMapper;
        this.balanceMapper = balanceMapper;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public String ensureOpen(String tenantId, String mchNo) {
        if (isBlank(tenantId) || isBlank(mchNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "租户或商户号为空");
        }
        AccountPO existing = accountMapper.selectOne(new Query<AccountPO>()
                .eq("tenant_id", tenantId).eq("account_type", ACCOUNT_TYPE_MCH).eq("owner_no", mchNo)
                .orderByAsc("id").last("LIMIT 1"));
        if (existing != null) {
            ensureBalance(tenantId, existing.accountNo);
            return existing.accountNo;
        }
        String[] accountNo = new String[1];
        transactionTemplate.executeWithoutResult(status -> {
            AccountPO account = new AccountPO();
            account.accountNo = "AC" + System.currentTimeMillis()
                    + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
            account.tenantId = tenantId;
            account.accountType = ACCOUNT_TYPE_MCH;
            account.ownerNo = mchNo;
            account.currency = CURRENCY_CNY;
            account.status = "ACTIVE";
            account.openedAt = LocalDateTime.now();
            accountMapper.insert(account);

            AccountBalancePO balance = new AccountBalancePO();
            balance.accountNo = account.accountNo;
            balance.tenantId = tenantId;
            balance.accountType = ACCOUNT_TYPE_MCH;
            balance.currency = CURRENCY_CNY;
            balance.balance = 0L;
            balance.available = 0L;
            balance.frozen = 0L;
            balance.inTransit = 0L;
            balance.lastCheckAt = LocalDateTime.now();
            balanceMapper.insert(balance);
            accountNo[0] = account.accountNo;
        });
        return accountNo[0];
    }

    /** 主档在、余额缺失时补齐零余额，仍不重置已有余额。 */
    private void ensureBalance(String tenantId, String accountNo) {
        AccountBalancePO balance = balanceMapper.selectOne(new Query<AccountBalancePO>()
                .eq("tenant_id", tenantId).eq("account_no", accountNo).orderByAsc("id").last("LIMIT 1"));
        if (balance != null) {
            return;
        }
        transactionTemplate.executeWithoutResult(status -> {
            AccountBalancePO created = new AccountBalancePO();
            created.accountNo = accountNo;
            created.tenantId = tenantId;
            created.accountType = ACCOUNT_TYPE_MCH;
            created.currency = CURRENCY_CNY;
            created.balance = 0L;
            created.available = 0L;
            created.frozen = 0L;
            created.inTransit = 0L;
            created.lastCheckAt = LocalDateTime.now();
            balanceMapper.insert(created);
        });
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
