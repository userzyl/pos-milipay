package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.StoreRepository;
import com.pay.milipay.merchant.repository.model.StorePO;
import com.pay.milipay.merchant.mapper.StoreMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class StoreRepositoryImpl extends AbstractRepository<StorePO, StoreMapper> implements StoreRepository {

    public StoreRepositoryImpl(StoreMapper mapper) {
        super(mapper);
    }
}
