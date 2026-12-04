package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.entity.SpContractPO;
import org.apache.ibatis.annotations.Mapper;

/** sp_contract 基础 CRUD；复杂查询必须显式带 tenant 谓词。 */
@Mapper
public interface SpContractMapper extends BaseMapper<SpContractPO> {
}
