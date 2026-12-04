package com.pay.milipay.notify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.notify.entity.OutboxMessagePO;
import org.apache.ibatis.annotations.Mapper;

/** Outbox Mapper（平台库）。 */
@Mapper
public interface OutboxMessageMapper extends BaseMapper<OutboxMessagePO> {
}
