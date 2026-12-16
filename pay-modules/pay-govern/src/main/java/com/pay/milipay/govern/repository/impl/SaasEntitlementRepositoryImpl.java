package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.SaasEntitlementRepository;
import com.pay.milipay.govern.repository.model.SaasEntitlementPO;
import com.pay.milipay.govern.mapper.SaasEntitlementMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class SaasEntitlementRepositoryImpl extends AbstractRepository<SaasEntitlementPO, SaasEntitlementMapper> implements SaasEntitlementRepository {

    public SaasEntitlementRepositoryImpl(SaasEntitlementMapper mapper) {
        super(mapper);
    }
}
