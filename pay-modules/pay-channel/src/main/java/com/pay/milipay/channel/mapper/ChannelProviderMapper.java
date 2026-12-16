package com.pay.milipay.channel.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.channel.repository.model.ChannelProviderPO;
import org.apache.ibatis.annotations.Mapper;

/** channel_provider 基础 CRUD（S12：平台域只读主数据）；复杂查询必须显式带谓词。 */
@Mapper
public interface ChannelProviderMapper extends BaseMapper<ChannelProviderPO> {
}
