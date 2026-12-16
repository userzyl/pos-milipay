package com.pay.milipay.settle.repository.impl;

import com.pay.milipay.settle.repository.ProfitOrderRepository;
import com.pay.milipay.settle.repository.model.ProfitOrderPO;
import com.pay.milipay.settle.mapper.ProfitOrderMapper;
import com.pay.milipay.settle.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class ProfitOrderRepositoryImpl extends AbstractRepository<ProfitOrderPO, ProfitOrderMapper> implements ProfitOrderRepository {

    public ProfitOrderRepositoryImpl(ProfitOrderMapper mapper) {
        super(mapper);
    }
}
