package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.MchAppRepository;
import com.pay.milipay.merchant.repository.model.MchAppPO;
import com.pay.milipay.merchant.mapper.MchAppMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MchAppRepositoryImpl extends AbstractRepository<MchAppPO, MchAppMapper> implements MchAppRepository {

    public MchAppRepositoryImpl(MchAppMapper mapper) {
        super(mapper);
    }
}
