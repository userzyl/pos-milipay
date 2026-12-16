package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.repository.ChannelStatusMapRepository;
import com.pay.milipay.channel.repository.model.ChannelStatusMapPO;
import com.pay.milipay.channel.mapper.ChannelStatusMapMapper;
import com.pay.milipay.channel.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelStatusMapRepositoryImpl extends AbstractRepository<ChannelStatusMapPO, ChannelStatusMapMapper> implements ChannelStatusMapRepository {

    public ChannelStatusMapRepositoryImpl(ChannelStatusMapMapper mapper) {
        super(mapper);
    }
}
