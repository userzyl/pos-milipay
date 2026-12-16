package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.repository.ChannelRepository;
import com.pay.milipay.channel.repository.model.ChannelPO;
import com.pay.milipay.channel.mapper.ChannelMapper;
import com.pay.milipay.channel.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelRepositoryImpl extends AbstractRepository<ChannelPO, ChannelMapper> implements ChannelRepository {

    public ChannelRepositoryImpl(ChannelMapper mapper) {
        super(mapper);
    }
}
