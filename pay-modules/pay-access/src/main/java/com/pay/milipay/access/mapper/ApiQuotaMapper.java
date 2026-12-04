package com.pay.milipay.access.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.access.entity.ApiQuotaPO;
import org.apache.ibatis.annotations.Mapper;

/** ApiQuota Mapper：开放接入域 P 类表，走平台库会话。 */
@Mapper
public interface ApiQuotaMapper extends BaseMapper<ApiQuotaPO> {
}
