package com.pay.milipay.govern.tenantmapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.govern.repository.model.TenantWhiteLabelPO;
import org.apache.ibatis.annotations.Mapper;

/** {@code tenant_white_label} Mapper（tenant 库 V11 / §3.10）。 */
@Mapper
public interface TenantWhiteLabelMapper extends BaseMapper<TenantWhiteLabelPO> {
}
