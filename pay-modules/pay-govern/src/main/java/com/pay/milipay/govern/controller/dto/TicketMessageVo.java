package com.pay.milipay.govern.controller.dto;

import com.pay.milipay.govern.repository.model.TicketMessagePO;
import java.time.LocalDateTime;

/** 工单回复消息 VO；senderId 只回显工号，不含其它身份信息。 */
public class TicketMessageVo {

    public Long id;
    public String messageNo;
    public String ticketNo;
    public String tenantId;
    public String senderType;
    public String senderId;
    public String content;
    public LocalDateTime createdAt;

    public static TicketMessageVo of(TicketMessagePO src) {
        if (src == null) {
            return null;
        }
        TicketMessageVo v = new TicketMessageVo();
        v.id = src.id;
        v.messageNo = src.messageNo;
        v.ticketNo = src.ticketNo;
        v.tenantId = src.tenantId;
        v.senderType = src.senderType;
        v.senderId = src.senderId;
        v.content = src.content;
        v.createdAt = src.createdAt;
        return v;
    }
}
