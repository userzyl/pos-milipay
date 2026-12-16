package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.model.MerchantQualificationPO;
import org.apache.ibatis.annotations.Mapper;

/** merchant_qualification 持久层 CRUD；复杂查询一律 XML。 */
@Mapper
public interface MerchantQualificationMapper extends BaseMapper<MerchantQualificationPO> {
}
