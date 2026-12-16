package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.mapper.MerchantDispositionMapper;
import com.pay.milipay.merchant.repository.MerchantDispositionRepository;
import com.pay.milipay.merchant.repository.model.MerchantDispositionPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantDispositionRepositoryImpl
        extends AbstractRepository<MerchantDispositionPO, MerchantDispositionMapper>
        implements MerchantDispositionRepository {

    public MerchantDispositionRepositoryImpl(MerchantDispositionMapper mapper) {
        super(mapper);
    }
}
