package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.PromoterRepository;
import com.pay.milipay.merchant.repository.model.PromoterPO;
import com.pay.milipay.merchant.mapper.PromoterMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class PromoterRepositoryImpl extends AbstractRepository<PromoterPO, PromoterMapper> implements PromoterRepository {

    public PromoterRepositoryImpl(PromoterMapper mapper) {
        super(mapper);
    }
}
