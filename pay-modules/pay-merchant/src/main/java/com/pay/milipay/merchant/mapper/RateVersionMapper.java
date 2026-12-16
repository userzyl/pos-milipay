package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.model.RateVersionPO;
import org.apache.ibatis.annotations.Mapper;

/** rate_version 基础 CRUD；复杂查询必须显式带 tenant 谓词。 */
@Mapper
public interface RateVersionMapper extends BaseMapper<RateVersionPO> {
}
