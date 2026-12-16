package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.repository.SourceCapacityRepository;
import com.pay.milipay.channel.repository.model.SourceCapacityPO;
import com.pay.milipay.channel.mapper.SourceCapacityMapper;
import com.pay.milipay.channel.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class SourceCapacityRepositoryImpl extends AbstractRepository<SourceCapacityPO, SourceCapacityMapper> implements SourceCapacityRepository {

    public SourceCapacityRepositoryImpl(SourceCapacityMapper mapper) {
        super(mapper);
    }
}
