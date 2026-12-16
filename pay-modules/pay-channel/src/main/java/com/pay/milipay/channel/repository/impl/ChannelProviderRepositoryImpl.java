package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.repository.ChannelProviderRepository;
import com.pay.milipay.channel.repository.model.ChannelProviderPO;
import com.pay.milipay.channel.mapper.ChannelProviderMapper;
import com.pay.milipay.channel.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelProviderRepositoryImpl
        extends AbstractRepository<ChannelProviderPO, ChannelProviderMapper>
        implements ChannelProviderRepository {

    public ChannelProviderRepositoryImpl(ChannelProviderMapper mapper) {
        super(mapper);
    }
}
