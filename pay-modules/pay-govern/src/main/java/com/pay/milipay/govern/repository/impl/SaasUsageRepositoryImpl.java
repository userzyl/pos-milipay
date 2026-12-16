package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.SaasUsageRepository;
import com.pay.milipay.govern.repository.model.SaasUsagePO;
import com.pay.milipay.govern.tenantmapper.SaasUsageMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class SaasUsageRepositoryImpl extends AbstractRepository<SaasUsagePO, SaasUsageMapper> implements SaasUsageRepository {

    public SaasUsageRepositoryImpl(SaasUsageMapper mapper) {
        super(mapper);
    }
}
