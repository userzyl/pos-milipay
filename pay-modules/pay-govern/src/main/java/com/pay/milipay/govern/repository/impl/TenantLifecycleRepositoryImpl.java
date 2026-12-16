package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.TenantLifecycleRepository;
import com.pay.milipay.govern.repository.model.TenantLifecyclePO;
import com.pay.milipay.govern.tenantmapper.TenantLifecycleMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class TenantLifecycleRepositoryImpl extends AbstractRepository<TenantLifecyclePO, TenantLifecycleMapper> implements TenantLifecycleRepository {

    public TenantLifecycleRepositoryImpl(TenantLifecycleMapper mapper) {
        super(mapper);
    }
}
