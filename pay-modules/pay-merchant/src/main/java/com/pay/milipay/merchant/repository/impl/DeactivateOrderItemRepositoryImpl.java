package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.platform.mapper.DeactivateOrderItemMapper;
import com.pay.milipay.merchant.repository.DeactivateOrderItemRepository;
import com.pay.milipay.merchant.repository.model.DeactivateOrderItemPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class DeactivateOrderItemRepositoryImpl
        extends AbstractRepository<DeactivateOrderItemPO, DeactivateOrderItemMapper>
        implements DeactivateOrderItemRepository {

    public DeactivateOrderItemRepositoryImpl(DeactivateOrderItemMapper mapper) {
        super(mapper);
    }
}
