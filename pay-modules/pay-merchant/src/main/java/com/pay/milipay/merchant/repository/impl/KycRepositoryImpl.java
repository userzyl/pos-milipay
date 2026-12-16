package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.mapper.KycMapper;
import com.pay.milipay.merchant.repository.KycRepository;
import com.pay.milipay.merchant.repository.model.KycPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class KycRepositoryImpl extends AbstractRepository<KycPO, KycMapper>
        implements KycRepository {

    public KycRepositoryImpl(KycMapper mapper) {
        super(mapper);
    }
}
