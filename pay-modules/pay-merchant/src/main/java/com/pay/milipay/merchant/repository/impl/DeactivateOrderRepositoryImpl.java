package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.platform.mapper.DeactivateOrderMapper;
import com.pay.milipay.merchant.repository.DeactivateOrderRepository;
import com.pay.milipay.merchant.repository.model.DeactivateOrderPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class DeactivateOrderRepositoryImpl
        extends AbstractRepository<DeactivateOrderPO, DeactivateOrderMapper>
        implements DeactivateOrderRepository {

    public DeactivateOrderRepositoryImpl(DeactivateOrderMapper mapper) {
        super(mapper);
    }
}
