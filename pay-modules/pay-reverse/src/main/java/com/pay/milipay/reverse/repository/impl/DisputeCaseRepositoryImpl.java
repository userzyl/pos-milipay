package com.pay.milipay.reverse.repository.impl;

import com.pay.milipay.reverse.repository.DisputeCaseRepository;
import com.pay.milipay.reverse.repository.model.DisputeCasePO;
import com.pay.milipay.reverse.mapper.DisputeCaseMapper;
import com.pay.milipay.reverse.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.reverse", name = "enabled", havingValue = "true")
public class DisputeCaseRepositoryImpl extends AbstractRepository<DisputeCasePO, DisputeCaseMapper> implements DisputeCaseRepository {

    public DisputeCaseRepositoryImpl(DisputeCaseMapper mapper) {
        super(mapper);
    }
}
