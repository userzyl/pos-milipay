package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.PromoterRelationRepository;
import com.pay.milipay.merchant.repository.model.PromoterRelationPO;
import com.pay.milipay.merchant.mapper.PromoterRelationMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class PromoterRelationRepositoryImpl extends AbstractRepository<PromoterRelationPO, PromoterRelationMapper> implements PromoterRelationRepository {

    public PromoterRelationRepositoryImpl(PromoterRelationMapper mapper) {
        super(mapper);
    }
}
