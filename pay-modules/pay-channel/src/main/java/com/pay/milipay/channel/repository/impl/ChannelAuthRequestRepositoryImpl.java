package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.mapper.ChannelAuthRequestMapper;
import com.pay.milipay.channel.repository.ChannelAuthRequestRepository;
import com.pay.milipay.channel.repository.model.ChannelAuthRequestPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

/** F15 阶段 2：授权请求仓储实现。 */
@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelAuthRequestRepositoryImpl
        extends AbstractRepository<ChannelAuthRequestPO, ChannelAuthRequestMapper>
        implements ChannelAuthRequestRepository {

    private final ChannelAuthRequestMapper mapper;

    public ChannelAuthRequestRepositoryImpl(ChannelAuthRequestMapper mapper) {
        super(mapper);
        this.mapper = mapper;
    }

    @Override
    public ChannelAuthRequestPO selectByRequestNo(String tenantId, String authRequestNo) {
        return mapper.selectByRequestNo(tenantId, authRequestNo);
    }
}
