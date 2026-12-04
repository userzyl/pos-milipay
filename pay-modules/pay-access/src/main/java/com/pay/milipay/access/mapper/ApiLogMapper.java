package com.pay.milipay.access.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.access.entity.ApiLogPO;
import org.apache.ibatis.annotations.Mapper;

/** ApiLog Mapper：开放接入域 P 类表，走平台库会话。 */
@Mapper
public interface ApiLogMapper extends BaseMapper<ApiLogPO> {
}
