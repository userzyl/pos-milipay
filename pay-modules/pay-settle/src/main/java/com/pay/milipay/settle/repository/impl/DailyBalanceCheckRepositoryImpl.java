package com.pay.milipay.settle.repository.impl;

import com.pay.milipay.settle.mapper.DailyBalanceCheckMapper;
import com.pay.milipay.settle.repository.DailyBalanceCheckRepository;
import com.pay.milipay.settle.repository.model.DailyBalanceCheckPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class DailyBalanceCheckRepositoryImpl
        extends AbstractRepository<DailyBalanceCheckPO, DailyBalanceCheckMapper>
        implements DailyBalanceCheckRepository {

    public DailyBalanceCheckRepositoryImpl(DailyBalanceCheckMapper mapper) {
        super(mapper);
    }
}
