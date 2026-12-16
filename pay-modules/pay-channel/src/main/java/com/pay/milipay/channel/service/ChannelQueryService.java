package com.pay.milipay.channel.service;

import com.pay.milipay.contracts.channel.ChannelQueryApi;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface ChannelQueryService extends ChannelQueryApi {

    public List<SourceSnapshot> availableSources(String tenantId, String channelCode, String scene);
    public Set<String> capabilities(String channelCode);
    public boolean routable(String channelCode);
    public Optional<CostSnapshot> currentCost(String channelCode, String sourceNo);
    public boolean directExclusive(String channelCode, String sourceNo);
}
