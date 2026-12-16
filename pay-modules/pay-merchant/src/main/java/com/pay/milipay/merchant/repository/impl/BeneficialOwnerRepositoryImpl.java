package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.mapper.BeneficialOwnerMapper;
import com.pay.milipay.merchant.repository.BeneficialOwnerRepository;
import com.pay.milipay.merchant.repository.model.BeneficialOwnerPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class BeneficialOwnerRepositoryImpl
        extends AbstractRepository<BeneficialOwnerPO, BeneficialOwnerMapper>
        implements BeneficialOwnerRepository {

    public BeneficialOwnerRepositoryImpl(BeneficialOwnerMapper mapper) {
        super(mapper);
    }
}
