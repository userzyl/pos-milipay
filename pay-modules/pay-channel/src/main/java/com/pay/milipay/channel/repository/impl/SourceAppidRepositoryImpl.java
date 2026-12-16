package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.repository.SourceAppidRepository;
import com.pay.milipay.channel.repository.model.SourceAppidPO;
import com.pay.milipay.channel.mapper.SourceAppidMapper;
import com.pay.milipay.channel.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class SourceAppidRepositoryImpl extends AbstractRepository<SourceAppidPO, SourceAppidMapper> implements SourceAppidRepository {

    public SourceAppidRepositoryImpl(SourceAppidMapper mapper) {
        super(mapper);
    }
}
