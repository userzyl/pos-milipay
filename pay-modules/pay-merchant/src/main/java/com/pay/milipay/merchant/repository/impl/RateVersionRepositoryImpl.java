package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.RateVersionRepository;
import com.pay.milipay.merchant.repository.model.RateVersionPO;
import com.pay.milipay.merchant.mapper.RateVersionMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class RateVersionRepositoryImpl extends AbstractRepository<RateVersionPO, RateVersionMapper> implements RateVersionRepository {

    public RateVersionRepositoryImpl(RateVersionMapper mapper) {
        super(mapper);
    }
}
