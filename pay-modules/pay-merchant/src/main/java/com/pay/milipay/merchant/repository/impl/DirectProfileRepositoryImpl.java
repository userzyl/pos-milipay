package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.DirectProfileRepository;
import com.pay.milipay.merchant.repository.model.DirectProfilePO;
import com.pay.milipay.merchant.mapper.DirectProfileMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class DirectProfileRepositoryImpl extends AbstractRepository<DirectProfilePO, DirectProfileMapper> implements DirectProfileRepository {

    public DirectProfileRepositoryImpl(DirectProfileMapper mapper) {
        super(mapper);
    }
}
