package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.TenantWhiteLabelRepository;
import com.pay.milipay.govern.repository.model.TenantWhiteLabelPO;
import com.pay.milipay.govern.tenantmapper.TenantWhiteLabelMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class TenantWhiteLabelRepositoryImpl
        extends AbstractRepository<TenantWhiteLabelPO, TenantWhiteLabelMapper>
        implements TenantWhiteLabelRepository {

    public TenantWhiteLabelRepositoryImpl(TenantWhiteLabelMapper mapper) {
        super(mapper);
    }
}
