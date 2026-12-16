package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.mapper.MerchantRiskAssessmentMapper;
import com.pay.milipay.merchant.repository.MerchantRiskAssessmentRepository;
import com.pay.milipay.merchant.repository.model.MerchantRiskAssessmentPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantRiskAssessmentRepositoryImpl
        extends AbstractRepository<MerchantRiskAssessmentPO, MerchantRiskAssessmentMapper>
        implements MerchantRiskAssessmentRepository {

    public MerchantRiskAssessmentRepositoryImpl(MerchantRiskAssessmentMapper mapper) {
        super(mapper);
    }
}
