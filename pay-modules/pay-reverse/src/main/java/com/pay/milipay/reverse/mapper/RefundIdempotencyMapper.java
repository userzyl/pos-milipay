package com.pay.milipay.reverse.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.reverse.repository.model.IdempotencyRecordPO;
import org.apache.ibatis.annotations.Mapper;

/** IdempotencyRecord Mapper（逆向域平台库）。 */
@Mapper
public interface RefundIdempotencyMapper extends BaseMapper<IdempotencyRecordPO> {
}
