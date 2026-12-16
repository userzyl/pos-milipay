package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.mapper.ChannelApiConfigMapper;
import com.pay.milipay.channel.repository.ChannelApiConfigRepository;
import com.pay.milipay.channel.repository.model.ChannelApiConfigPO;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelApiConfigRepositoryImpl
        extends AbstractRepository<ChannelApiConfigPO, ChannelApiConfigMapper>
        implements ChannelApiConfigRepository {

    private final ChannelApiConfigMapper mapper;

    public ChannelApiConfigRepositoryImpl(ChannelApiConfigMapper mapper) {
        super(mapper);
        this.mapper = mapper;
    }

    @Override
    public List<ChannelApiConfigPO> selectEnabledByChannel(String channelCode) {
        return mapper.selectEnabledByChannel(channelCode);
    }

    @Override
    public List<ChannelApiConfigPO> selectEnabledByChannelAndMode(String channelCode, String mode) {
        return mapper.selectEnabledByChannelAndMode(channelCode, mode);
    }
}
