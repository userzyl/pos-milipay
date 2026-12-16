package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.model.MerchantRiskAssessmentPO;
import org.apache.ibatis.annotations.Mapper;

/** merchant_risk_assessment 基础 CRUD。 */
@Mapper
public interface MerchantRiskAssessmentMapper extends BaseMapper<MerchantRiskAssessmentPO> {
}
