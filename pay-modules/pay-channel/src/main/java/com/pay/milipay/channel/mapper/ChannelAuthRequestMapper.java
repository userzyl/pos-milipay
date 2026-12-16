package com.pay.milipay.channel.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.channel.repository.model.ChannelAuthRequestPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** F15 阶段 2：授权请求台账。 */
@Mapper
public interface ChannelAuthRequestMapper extends BaseMapper<ChannelAuthRequestPO> {

    ChannelAuthRequestPO selectByRequestNo(@Param("tenantId") String tenantId,
                                           @Param("authRequestNo") String authRequestNo);
}
