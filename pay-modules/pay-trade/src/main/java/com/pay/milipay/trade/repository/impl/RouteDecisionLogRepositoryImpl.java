package com.pay.milipay.trade.repository.impl;

import com.pay.milipay.trade.repository.RouteDecisionLogRepository;
import com.pay.milipay.trade.repository.model.RouteDecisionLogPO;
import com.pay.milipay.trade.mapper.RouteDecisionLogMapper;
import com.pay.milipay.trade.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class RouteDecisionLogRepositoryImpl extends AbstractRepository<RouteDecisionLogPO, RouteDecisionLogMapper> implements RouteDecisionLogRepository {

    public RouteDecisionLogRepositoryImpl(RouteDecisionLogMapper mapper) {
        super(mapper);
    }
}
