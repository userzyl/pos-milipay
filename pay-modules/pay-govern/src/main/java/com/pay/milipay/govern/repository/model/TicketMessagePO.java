package com.pay.milipay.govern.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** ticket_message（V27）：工单回复消息；只增不改，tenant 必须随工单校验。 */
@TableName("ticket_message")
public class TicketMessagePO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;

    /** message_no */
    public String messageNo;
    /** ticket_no */
    public String ticketNo;
    /** tenant_id */
    public String tenantId;
    /** PARTNER / PLATFORM */
    public String senderType;
    /** sender_id */
    public String senderId;
    /** content */
    public String content;
}
