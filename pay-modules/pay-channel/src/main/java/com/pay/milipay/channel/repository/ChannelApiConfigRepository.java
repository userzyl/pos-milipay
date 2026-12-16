package com.pay.milipay.channel.repository;

import com.pay.milipay.channel.repository.model.ChannelApiConfigPO;
import java.util.List;

/** channel_api_config；平台只读配置表，按 mode 区分直连与服务商模式。 */
public interface ChannelApiConfigRepository extends BaseRepository<ChannelApiConfigPO> {

    List<ChannelApiConfigPO> selectEnabledByChannel(String channelCode);

    List<ChannelApiConfigPO> selectEnabledByChannelAndMode(String channelCode, String mode);
}
