package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.mapper.TenantDegradeLevelMapper;
import com.pay.milipay.govern.repository.TenantDegradeLevelRepository;
import com.pay.milipay.govern.repository.model.TenantDegradeLevelPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class TenantDegradeLevelRepositoryImpl
        extends AbstractRepository<TenantDegradeLevelPO, TenantDegradeLevelMapper>
        implements TenantDegradeLevelRepository {

    public TenantDegradeLevelRepositoryImpl(TenantDegradeLevelMapper mapper) {
        super(mapper);
    }
}