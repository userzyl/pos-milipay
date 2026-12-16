package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.SpDepositRepository;
import com.pay.milipay.merchant.repository.model.SpDepositPO;
import com.pay.milipay.merchant.mapper.SpDepositMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class SpDepositRepositoryImpl extends AbstractRepository<SpDepositPO, SpDepositMapper> implements SpDepositRepository {

    public SpDepositRepositoryImpl(SpDepositMapper mapper) {
        super(mapper);
    }
}
