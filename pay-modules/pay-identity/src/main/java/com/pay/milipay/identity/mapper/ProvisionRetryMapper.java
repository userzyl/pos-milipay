package com.pay.milipay.identity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.identity.repository.model.ProvisionRetryPO;
import org.apache.ibatis.annotations.Mapper;

/** {@code provision_retry} Mapper（V58 / §3.11.6 开通补偿）。 */
@Mapper
public interface ProvisionRetryMapper extends BaseMapper<ProvisionRetryPO> {
}
