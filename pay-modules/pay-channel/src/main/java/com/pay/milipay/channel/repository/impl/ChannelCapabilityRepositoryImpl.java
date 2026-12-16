package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.repository.ChannelCapabilityRepository;
import com.pay.milipay.channel.repository.model.ChannelCapabilityPO;
import com.pay.milipay.channel.mapper.ChannelCapabilityMapper;
import com.pay.milipay.channel.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelCapabilityRepositoryImpl extends AbstractRepository<ChannelCapabilityPO, ChannelCapabilityMapper> implements ChannelCapabilityRepository {

    public ChannelCapabilityRepositoryImpl(ChannelCapabilityMapper mapper) {
        super(mapper);
    }
}
