package com.pay.milipay.channel.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.channel.repository.model.SourceParamPO;
import org.apache.ibatis.annotations.Mapper;

/** source_param 基础 CRUD；复杂查询必须显式带 tenant/owner 谓词。 */
@Mapper
public interface SourceParamMapper extends BaseMapper<SourceParamPO> {
}
