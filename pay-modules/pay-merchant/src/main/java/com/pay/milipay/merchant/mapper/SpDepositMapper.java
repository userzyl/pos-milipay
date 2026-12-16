package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.model.SpDepositPO;
import org.apache.ibatis.annotations.Mapper;

/** sp_deposit 基础 CRUD；复杂查询必须显式带 tenant 谓词。 */
@Mapper
public interface SpDepositMapper extends BaseMapper<SpDepositPO> {
}
