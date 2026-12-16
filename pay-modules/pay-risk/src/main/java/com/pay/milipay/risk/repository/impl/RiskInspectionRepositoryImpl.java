package com.pay.milipay.risk.repository.impl;

import com.pay.milipay.risk.repository.RiskInspectionRepository;
import com.pay.milipay.risk.repository.model.RiskInspectionPO;
import com.pay.milipay.risk.mapper.RiskInspectionMapper;
import com.pay.milipay.risk.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class RiskInspectionRepositoryImpl extends AbstractRepository<RiskInspectionPO, RiskInspectionMapper> implements RiskInspectionRepository {

    public RiskInspectionRepositoryImpl(RiskInspectionMapper mapper) {
        super(mapper);
    }
}
