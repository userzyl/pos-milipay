package com.pay.milipay.route.repository.impl;

import com.pay.milipay.route.repository.RouteRuleRepository;
import com.pay.milipay.route.repository.model.RouteRulePO;
import com.pay.milipay.route.mapper.RouteRuleMapper;
import com.pay.milipay.route.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
public class RouteRuleRepositoryImpl extends AbstractRepository<RouteRulePO, RouteRuleMapper> implements RouteRuleRepository {

    public RouteRuleRepositoryImpl(RouteRuleMapper mapper) {
        super(mapper);
    }
}
