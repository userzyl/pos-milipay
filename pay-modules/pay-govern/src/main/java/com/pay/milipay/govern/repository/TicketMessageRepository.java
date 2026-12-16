package com.pay.milipay.govern.repository;

import com.pay.milipay.govern.repository.model.TicketMessagePO;

/** ticket_message 基础 CRUD；查询必须显式带 tenant 谓词。 */
public interface TicketMessageRepository extends BaseRepository<TicketMessagePO> {
}
