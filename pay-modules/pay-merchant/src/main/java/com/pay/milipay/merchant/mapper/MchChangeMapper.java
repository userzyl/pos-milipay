package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.repository.model.MchChangePO;
import org.apache.ibatis.annotations.Mapper;

/** mch_change 基础 CRUD；复杂查询必须显式带 tenant 谓词。 */
@Mapper
public interface MchChangeMapper extends BaseMapper<MchChangePO> {
}
