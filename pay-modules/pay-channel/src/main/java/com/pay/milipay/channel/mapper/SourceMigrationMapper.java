package com.pay.milipay.channel.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.channel.repository.model.SourceMigrationPO;
import org.apache.ibatis.annotations.Mapper;

/** source_migration 基础 CRUD；迁移单只增不改（状态字段除外）。 */
@Mapper
public interface SourceMigrationMapper extends BaseMapper<SourceMigrationPO> {
}
