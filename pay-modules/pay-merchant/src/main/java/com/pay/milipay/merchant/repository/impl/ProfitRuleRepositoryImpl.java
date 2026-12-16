package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.ProfitRuleRepository;
import com.pay.milipay.merchant.repository.model.ProfitRulePO;
import com.pay.milipay.merchant.mapper.ProfitRuleMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class ProfitRuleRepositoryImpl extends AbstractRepository<ProfitRulePO, ProfitRuleMapper> implements ProfitRuleRepository {

    public ProfitRuleRepositoryImpl(ProfitRuleMapper mapper) {
        super(mapper);
    }
}
