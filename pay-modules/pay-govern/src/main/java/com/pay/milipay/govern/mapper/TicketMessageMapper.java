package com.pay.milipay.govern.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.govern.repository.model.TicketMessagePO;
import org.apache.ibatis.annotations.Mapper;

/** ticket_message 基础 CRUD；查询必须显式带 tenant 谓词。 */
@Mapper
public interface TicketMessageMapper extends BaseMapper<TicketMessagePO> {
}
