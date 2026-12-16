package com.pay.milipay.settle.repository.impl;

import com.pay.milipay.settle.repository.ProfitBillRepository;
import com.pay.milipay.settle.repository.model.ProfitBillPO;
import com.pay.milipay.settle.mapper.ProfitBillMapper;
import com.pay.milipay.settle.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class ProfitBillRepositoryImpl extends AbstractRepository<ProfitBillPO, ProfitBillMapper> implements ProfitBillRepository {

    public ProfitBillRepositoryImpl(ProfitBillMapper mapper) {
        super(mapper);
    }
}
