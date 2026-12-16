package com.pay.milipay.route.repository.impl;

import com.pay.milipay.route.repository.DegradeSwitchRepository;
import com.pay.milipay.route.repository.model.DegradeSwitchPO;
import com.pay.milipay.route.mapper.DegradeSwitchMapper;
import com.pay.milipay.route.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
public class DegradeSwitchRepositoryImpl extends AbstractRepository<DegradeSwitchPO, DegradeSwitchMapper> implements DegradeSwitchRepository {

    public DegradeSwitchRepositoryImpl(DegradeSwitchMapper mapper) {
        super(mapper);
    }
}
