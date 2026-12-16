package com.pay.milipay.govern.service;

import com.pay.milipay.govern.repository.model.AlertRecordPO;
import com.pay.milipay.govern.repository.model.TicketMessagePO;
import com.pay.milipay.govern.repository.model.TicketPO;
import java.util.List;

public interface TicketAlertService {

    public TicketPO createTicket(String ticketType, String tenantId, String priority, String source, String subject);
    /** 服务商回复工单：tenant 归属校验、首响与 SLA 回写。 */
    public TicketMessagePO reply(String tenantId, String ticketNo, String senderType,
                                 String senderId, String content);
    public TicketPO assign(String ticketNo, String assignee);
    public TicketPO resolve(String ticketNo);
    public List<TicketPO> ticketsByTenant(String tenantId, String status);
    public TicketPO ticket(String tenantId, String ticketNo);
    public List<TicketPO> tickets(String status);
    public AlertRecordPO raiseAlert(String level, String ruleCode, String objectRef);
    public AlertRecordPO ackAlert(String alertNo, String handler);
    public AlertRecordPO resolveAlert(String alertNo);
    public List<AlertRecordPO> alerts(String level);
}
