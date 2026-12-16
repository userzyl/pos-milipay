package com.pay.milipay.merchant.platform.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.model.GuaranteeFlowPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * guarantee_flow 在平台库。置于 merchant.platform.mapper，由平台会话扫描；
 * 不能放进 merchant.mapper（该包绑定租户库，会写错 schema）。
 */
@Mapper
public interface GuaranteeFlowMapper extends BaseMapper<GuaranteeFlowPO> {
}
