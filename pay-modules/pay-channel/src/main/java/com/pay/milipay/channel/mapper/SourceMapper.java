package com.pay.milipay.channel.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.channel.entity.SourcePO;
import org.apache.ibatis.annotations.Mapper;

/** source 基础 CRUD；复杂查询必须显式带 tenant/owner 谓词。 */
@Mapper
public interface SourceMapper extends BaseMapper<SourcePO> {
}
