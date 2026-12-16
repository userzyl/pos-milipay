package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.SpContractRepository;
import com.pay.milipay.merchant.repository.model.SpContractPO;
import com.pay.milipay.merchant.mapper.SpContractMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class SpContractRepositoryImpl extends AbstractRepository<SpContractPO, SpContractMapper> implements SpContractRepository {

    public SpContractRepositoryImpl(SpContractMapper mapper) {
        super(mapper);
    }
}
