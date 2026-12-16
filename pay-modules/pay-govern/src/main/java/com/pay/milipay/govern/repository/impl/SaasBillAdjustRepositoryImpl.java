package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.SaasBillAdjustRepository;
import com.pay.milipay.govern.repository.model.SaasBillAdjustPO;
import com.pay.milipay.govern.tenantmapper.SaasBillAdjustMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class SaasBillAdjustRepositoryImpl extends AbstractRepository<SaasBillAdjustPO, SaasBillAdjustMapper> implements SaasBillAdjustRepository {

    public SaasBillAdjustRepositoryImpl(SaasBillAdjustMapper mapper) {
        super(mapper);
    }
}
