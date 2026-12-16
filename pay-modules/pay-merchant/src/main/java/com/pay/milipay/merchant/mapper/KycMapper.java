package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.model.KycPO;
import org.apache.ibatis.annotations.Mapper;

/** kyc 基础 CRUD。 */
@Mapper
public interface KycMapper extends BaseMapper<KycPO> {
}
