package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.platform.mapper.GuaranteeFlowMapper;
import com.pay.milipay.merchant.repository.GuaranteeFlowRepository;
import com.pay.milipay.merchant.repository.model.GuaranteeFlowPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class GuaranteeFlowRepositoryImpl
        extends AbstractRepository<GuaranteeFlowPO, GuaranteeFlowMapper>
        implements GuaranteeFlowRepository {

    public GuaranteeFlowRepositoryImpl(GuaranteeFlowMapper mapper) {
        super(mapper);
    }
}
