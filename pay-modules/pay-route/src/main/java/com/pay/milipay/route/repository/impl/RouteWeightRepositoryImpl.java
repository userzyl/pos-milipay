package com.pay.milipay.route.repository.impl;

import com.pay.milipay.route.repository.RouteWeightRepository;
import com.pay.milipay.route.repository.model.RouteWeightPO;
import com.pay.milipay.route.mapper.RouteWeightMapper;
import com.pay.milipay.route.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
public class RouteWeightRepositoryImpl extends AbstractRepository<RouteWeightPO, RouteWeightMapper> implements RouteWeightRepository {

    public RouteWeightRepositoryImpl(RouteWeightMapper mapper) {
        super(mapper);
    }
}
