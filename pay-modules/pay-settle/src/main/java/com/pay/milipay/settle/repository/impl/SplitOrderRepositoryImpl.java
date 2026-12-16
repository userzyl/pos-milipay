package com.pay.milipay.settle.repository.impl;

import com.pay.milipay.settle.repository.SplitOrderRepository;
import com.pay.milipay.settle.repository.model.SplitOrderPO;
import com.pay.milipay.settle.mapper.SplitOrderMapper;
import com.pay.milipay.settle.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SplitOrderRepositoryImpl extends AbstractRepository<SplitOrderPO, SplitOrderMapper> implements SplitOrderRepository {

    private final SplitOrderMapper mapper;

    public SplitOrderRepositoryImpl(SplitOrderMapper mapper) {
        super(mapper);
        this.mapper = mapper;
    }

    @Override
    public int countPendingReverse(String tenantId) {
        return mapper.countPendingReverse(tenantId);
    }
}
