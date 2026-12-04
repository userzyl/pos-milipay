package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.entity.MchProfilePO;
import org.apache.ibatis.annotations.Mapper;

/** mch_profile 基础 CRUD；复杂查询必须显式带 tenant 谓词。 */
@Mapper
public interface MchProfileMapper extends BaseMapper<MchProfilePO> {
}
