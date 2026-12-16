package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.TenantDomainBindingRepository;
import com.pay.milipay.govern.repository.model.TenantDomainBindingPO;
import com.pay.milipay.govern.tenantmapper.TenantDomainBindingMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class TenantDomainBindingRepositoryImpl
        extends AbstractRepository<TenantDomainBindingPO, TenantDomainBindingMapper>
        implements TenantDomainBindingRepository {

    public TenantDomainBindingRepositoryImpl(TenantDomainBindingMapper mapper) {
        super(mapper);
    }
}
