package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.repository.CostVersionRepository;
import com.pay.milipay.channel.repository.model.CostVersionPO;
import com.pay.milipay.channel.mapper.CostVersionMapper;
import com.pay.milipay.channel.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class CostVersionRepositoryImpl extends AbstractRepository<CostVersionPO, CostVersionMapper> implements CostVersionRepository {

    public CostVersionRepositoryImpl(CostVersionMapper mapper) {
        super(mapper);
    }
}
