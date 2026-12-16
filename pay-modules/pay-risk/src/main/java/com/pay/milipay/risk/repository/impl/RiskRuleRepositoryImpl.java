package com.pay.milipay.risk.repository.impl;

import com.pay.milipay.risk.repository.RiskRuleRepository;
import com.pay.milipay.risk.repository.model.RiskRulePO;
import com.pay.milipay.risk.mapper.RiskRuleMapper;
import com.pay.milipay.risk.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class RiskRuleRepositoryImpl extends AbstractRepository<RiskRulePO, RiskRuleMapper> implements RiskRuleRepository {

    public RiskRuleRepositoryImpl(RiskRuleMapper mapper) {
        super(mapper);
    }
}
