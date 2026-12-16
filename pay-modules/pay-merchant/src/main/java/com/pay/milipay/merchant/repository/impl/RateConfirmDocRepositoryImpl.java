package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.RateConfirmDocRepository;
import com.pay.milipay.merchant.repository.model.RateConfirmDocPO;
import com.pay.milipay.merchant.mapper.RateConfirmDocMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class RateConfirmDocRepositoryImpl extends AbstractRepository<RateConfirmDocPO, RateConfirmDocMapper> implements RateConfirmDocRepository {

    public RateConfirmDocRepositoryImpl(RateConfirmDocMapper mapper) {
        super(mapper);
    }
}
