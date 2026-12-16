package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.repository.ChannelMaintainWindowRepository;
import com.pay.milipay.channel.repository.model.ChannelMaintainWindowPO;
import com.pay.milipay.channel.mapper.ChannelMaintainWindowMapper;
import com.pay.milipay.channel.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelMaintainWindowRepositoryImpl extends AbstractRepository<ChannelMaintainWindowPO, ChannelMaintainWindowMapper> implements ChannelMaintainWindowRepository {

    public ChannelMaintainWindowRepositoryImpl(ChannelMaintainWindowMapper mapper) {
        super(mapper);
    }
}
