package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.model.BeneficialOwnerPO;
import org.apache.ibatis.annotations.Mapper;

/** beneficial_owner 基础 CRUD。 */
@Mapper
public interface BeneficialOwnerMapper extends BaseMapper<BeneficialOwnerPO> {
}
