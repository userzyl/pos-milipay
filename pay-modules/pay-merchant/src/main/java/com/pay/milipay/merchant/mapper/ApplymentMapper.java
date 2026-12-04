package com.pay.milipay.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.merchant.entity.ApplymentPO;
import org.apache.ibatis.annotations.Mapper;

/** applyment 基础 CRUD；复杂查询必须显式带 tenant 谓词。 */
@Mapper
public interface ApplymentMapper extends BaseMapper<ApplymentPO> {
}
