package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.model.DmChannelConfigPO;
import org.apache.ibatis.annotations.Mapper;

/** dm_channel_config 基础 CRUD；查询必须显式带 tenant_id 谓词。 */
@Mapper
public interface DmChannelConfigMapper extends BaseMapper<DmChannelConfigPO> {
}
