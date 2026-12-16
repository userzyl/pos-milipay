package com.pay.milipay.risk.repository.impl;

import com.pay.milipay.risk.repository.RiskListRepository;
import com.pay.milipay.risk.repository.model.RiskListPO;
import com.pay.milipay.risk.mapper.RiskListMapper;
import com.pay.milipay.risk.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class RiskListRepositoryImpl extends AbstractRepository<RiskListPO, RiskListMapper> implements RiskListRepository {

    public RiskListRepositoryImpl(RiskListMapper mapper) {
        super(mapper);
    }
}
