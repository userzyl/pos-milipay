package com.pay.milipay.risk.tenantmapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.risk.repository.model.DispositionRecordPO;
import org.apache.ibatis.annotations.Mapper;

/** 处置记录 Mapper：表在租户库（T 类），必须走 tenant 会话。 */
@Mapper
public interface DispositionRecordMapper extends BaseMapper<DispositionRecordPO> {
}
