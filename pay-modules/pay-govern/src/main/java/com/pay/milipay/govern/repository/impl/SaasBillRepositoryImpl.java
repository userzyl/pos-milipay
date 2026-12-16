package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.SaasBillRepository;
import com.pay.milipay.govern.repository.model.SaasBillPO;
import com.pay.milipay.govern.tenantmapper.SaasBillMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class SaasBillRepositoryImpl extends AbstractRepository<SaasBillPO, SaasBillMapper> implements SaasBillRepository {

    public SaasBillRepositoryImpl(SaasBillMapper mapper) {
        super(mapper);
    }
}
