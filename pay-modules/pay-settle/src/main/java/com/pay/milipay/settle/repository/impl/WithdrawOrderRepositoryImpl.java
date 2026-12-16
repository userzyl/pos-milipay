package com.pay.milipay.settle.repository.impl;

import com.pay.milipay.settle.mapper.WithdrawOrderMapper;
import com.pay.milipay.settle.repository.WithdrawOrderRepository;
import com.pay.milipay.settle.repository.model.WithdrawOrderPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class WithdrawOrderRepositoryImpl extends AbstractRepository<WithdrawOrderPO, WithdrawOrderMapper> implements WithdrawOrderRepository {

    public WithdrawOrderRepositoryImpl(WithdrawOrderMapper mapper) {
        super(mapper);
    }
}
