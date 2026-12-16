package com.pay.milipay.channel.repository;

import com.pay.milipay.channel.repository.model.ChannelAuthRequestPO;

/** F15 阶段 2：授权请求仓储。 */
public interface ChannelAuthRequestRepository extends BaseRepository<ChannelAuthRequestPO> {

    ChannelAuthRequestPO selectByRequestNo(String tenantId, String authRequestNo);
}
