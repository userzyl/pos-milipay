package com.pay.milipay.trade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.trade.entity.IdempotencyRecordPO;
import org.apache.ibatis.annotations.Mapper;

/** IdempotencyRecord Mapper（交易域平台库）。 */
@Mapper
public interface IdempotencyRecordMapper extends BaseMapper<IdempotencyRecordPO> {
}
