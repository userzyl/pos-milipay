package com.pay.milipay.settle.repository.impl;

import com.pay.milipay.settle.repository.AccountRepository;
import com.pay.milipay.settle.repository.model.AccountPO;
import com.pay.milipay.settle.mapper.AccountMapper;
import com.pay.milipay.settle.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class AccountRepositoryImpl extends AbstractRepository<AccountPO, AccountMapper> implements AccountRepository {

    public AccountRepositoryImpl(AccountMapper mapper) {
        super(mapper);
    }
}
