package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.SpProfileRepository;
import com.pay.milipay.merchant.repository.model.SpProfilePO;
import com.pay.milipay.merchant.mapper.SpProfileMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class SpProfileRepositoryImpl extends AbstractRepository<SpProfilePO, SpProfileMapper> implements SpProfileRepository {

    public SpProfileRepositoryImpl(SpProfileMapper mapper) {
        super(mapper);
    }
}
