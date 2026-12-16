package com.pay.milipay.settle.repository.impl;

import com.pay.milipay.settle.repository.AccountFlowRepository;
import com.pay.milipay.settle.repository.model.AccountFlowPO;
import com.pay.milipay.settle.mapper.AccountFlowMapper;
import com.pay.milipay.settle.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class AccountFlowRepositoryImpl extends AbstractRepository<AccountFlowPO, AccountFlowMapper> implements AccountFlowRepository {

    public AccountFlowRepositoryImpl(AccountFlowMapper mapper) {
        super(mapper);
    }
}
