package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.mapper.AgentProfitRuleMapper;
import com.pay.milipay.merchant.repository.AgentProfitRuleRepository;
import com.pay.milipay.merchant.repository.model.AgentProfitRulePO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class AgentProfitRuleRepositoryImpl
        extends AbstractRepository<AgentProfitRulePO, AgentProfitRuleMapper>
        implements AgentProfitRuleRepository {

    public AgentProfitRuleRepositoryImpl(AgentProfitRuleMapper mapper) {
        super(mapper);
    }
}
