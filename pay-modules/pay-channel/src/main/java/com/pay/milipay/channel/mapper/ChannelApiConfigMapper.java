package com.pay.milipay.channel.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.channel.repository.model.ChannelApiConfigPO;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** channel_api_config 基础 CRUD + 按渠道/模式读取启用场景。 */
@Mapper
public interface ChannelApiConfigMapper extends BaseMapper<ChannelApiConfigPO> {

    List<ChannelApiConfigPO> selectEnabledByChannel(@Param("channelCode") String channelCode);

    List<ChannelApiConfigPO> selectEnabledByChannelAndMode(
            @Param("channelCode") String channelCode, @Param("mode") String mode);
}
