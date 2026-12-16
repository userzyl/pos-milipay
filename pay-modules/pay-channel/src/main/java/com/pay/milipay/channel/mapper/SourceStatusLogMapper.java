package com.pay.milipay.channel.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.channel.repository.model.SourceStatusLogPO;
import org.apache.ibatis.annotations.Mapper;

/** source_status_log 基础 CRUD；只增不改（审计轨迹）。 */
@Mapper
public interface SourceStatusLogMapper extends BaseMapper<SourceStatusLogPO> {
}
