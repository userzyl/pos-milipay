package com.pay.milipay.risk.repository.impl;

import com.pay.milipay.risk.repository.RiskLevelRepository;
import com.pay.milipay.risk.repository.model.RiskLevelPO;
import com.pay.milipay.risk.mapper.RiskLevelMapper;
import com.pay.milipay.risk.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class RiskLevelRepositoryImpl extends AbstractRepository<RiskLevelPO, RiskLevelMapper> implements RiskLevelRepository {

    public RiskLevelRepositoryImpl(RiskLevelMapper mapper) {
        super(mapper);
    }
}
