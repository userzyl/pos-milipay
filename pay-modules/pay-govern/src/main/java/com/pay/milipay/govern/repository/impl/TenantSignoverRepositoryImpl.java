package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.mapper.TenantSignoverMapper;
import com.pay.milipay.govern.repository.TenantSignoverRepository;
import com.pay.milipay.govern.repository.model.TenantSignoverPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class TenantSignoverRepositoryImpl
        extends AbstractRepository<TenantSignoverPO, TenantSignoverMapper>
        implements TenantSignoverRepository {

    public TenantSignoverRepositoryImpl(TenantSignoverMapper mapper) {
        super(mapper);
    }
}