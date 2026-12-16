package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.SaasPlanRepository;
import com.pay.milipay.govern.repository.model.SaasPlanPO;
import com.pay.milipay.govern.mapper.SaasPlanMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class SaasPlanRepositoryImpl extends AbstractRepository<SaasPlanPO, SaasPlanMapper> implements SaasPlanRepository {

    public SaasPlanRepositoryImpl(SaasPlanMapper mapper) {
        super(mapper);
    }
}
