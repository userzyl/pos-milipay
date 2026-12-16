package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.mapper.MerchantQualificationMapper;
import com.pay.milipay.merchant.repository.MerchantQualificationRepository;
import com.pay.milipay.merchant.repository.model.MerchantQualificationPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantQualificationRepositoryImpl
        extends AbstractRepository<MerchantQualificationPO, MerchantQualificationMapper>
        implements MerchantQualificationRepository {

    public MerchantQualificationRepositoryImpl(MerchantQualificationMapper mapper) {
        super(mapper);
    }
}
