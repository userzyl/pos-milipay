package com.pay.milipay.govern.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.govern.repository.model.TenantDegradeLogPO;
import org.apache.ibatis.annotations.Mapper;

/** tenant_degrade_log Mapper（V59 / §14.2）：只增不改。 */
@Mapper
public interface TenantDegradeLogMapper extends BaseMapper<TenantDegradeLogPO> {
}
