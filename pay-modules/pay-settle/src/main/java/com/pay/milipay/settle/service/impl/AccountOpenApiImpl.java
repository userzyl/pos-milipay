package com.pay.milipay.settle.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.settle.AccountOpenApi;
import com.pay.milipay.settle.repository.AccountBalanceRepository;
import com.pay.milipay.settle.repository.AccountRepository;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.model.AccountBalancePO;
import com.pay.milipay.settle.repository.model.AccountPO;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 账户开通实现（M-03）：account + account_balance 同事务幂等创建，余额初始为 0。
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class AccountOpenApiImpl implements AccountOpenApi {

    private final AccountRepository accountMapper;
    private final AccountBalanceRepository balanceMapper;
    private final org.springframework.transaction.support.TransactionTemplate transactionTemplate;

    public AccountOpenApiImpl(AccountRepository accountMapper,
                              AccountBalanceRepository balanceMapper,
                              org.springframework.transaction.support.TransactionTemplate transactionTemplate) {
        this.accountMapper = accountMapper;
        this.balanceMapper = balanceMapper;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public String open(String tenantId, String ownerNo, String accountType) {
        if (tenantId == null || tenantId.isBlank() || ownerNo == null || ownerNo.isBlank()
                || !("MCH".equals(accountType) || "SP".equals(accountType))) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "账户开通参数非法");
        }
        final String[] holder = new String[1];
        transactionTemplate.executeWithoutResult(status -> {
            AccountPO existing = accountMapper.selectOne(new Query<AccountPO>()
                    .eq("tenant_id", tenantId).eq("account_type", accountType)
                    .eq("owner_no", ownerNo).last("LIMIT 1"));
            if (existing != null) {
                holder[0] = existing.accountNo;
                return;
            }
            String accountNo = "AC" + System.currentTimeMillis()
                    + UUID.randomUUID().toString().substring(0, 4);
            AccountPO account = new AccountPO();
            account.accountNo = accountNo;
            account.tenantId = tenantId;
            account.accountType = accountType;
            account.ownerNo = ownerNo;
            account.currency = "CNY";
            account.status = "ACTIVE";
            account.openedAt = LocalDateTime.now();
            accountMapper.insert(account);

            AccountBalancePO balance = new AccountBalancePO();
            balance.accountNo = accountNo;
            balance.tenantId = tenantId;
            balance.accountType = accountType;
            balance.currency = "CNY";
            balance.balance = 0L;
            balance.available = 0L;
            balance.frozen = 0L;
            balance.inTransit = 0L;
            balanceMapper.insert(balance);
            holder[0] = accountNo;
        });
        return holder[0];
    }
}
