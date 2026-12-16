package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.MerchantLimitRepository;
import com.pay.milipay.merchant.repository.model.MerchantLimitPO;
import com.pay.milipay.merchant.mapper.MerchantLimitMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantLimitRepositoryImpl extends AbstractRepository<MerchantLimitPO, MerchantLimitMapper> implements MerchantLimitRepository {

    public MerchantLimitRepositoryImpl(MerchantLimitMapper mapper) {
        super(mapper);
    }
}
