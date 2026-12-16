package com.pay.milipay.settle.repository.impl;

import com.pay.milipay.settle.repository.AccountBalanceRepository;
import com.pay.milipay.settle.repository.model.AccountBalancePO;
import com.pay.milipay.settle.mapper.AccountBalanceMapper;
import com.pay.milipay.settle.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class AccountBalanceRepositoryImpl extends AbstractRepository<AccountBalancePO, AccountBalanceMapper> implements AccountBalanceRepository {

    public AccountBalanceRepositoryImpl(AccountBalanceMapper mapper) {
        super(mapper);
    }
}
