package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.SaasSubscriptionRepository;
import com.pay.milipay.govern.repository.model.SaasSubscriptionPO;
import com.pay.milipay.govern.tenantmapper.SaasSubscriptionMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class SaasSubscriptionRepositoryImpl extends AbstractRepository<SaasSubscriptionPO, SaasSubscriptionMapper> implements SaasSubscriptionRepository {

    public SaasSubscriptionRepositoryImpl(SaasSubscriptionMapper mapper) {
        super(mapper);
    }
}
