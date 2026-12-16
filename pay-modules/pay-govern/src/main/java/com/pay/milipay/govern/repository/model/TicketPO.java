package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("ticket")
public class TicketPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String ticketNo; public String ticketType; public String tenantId; public String priority; public String source;
 public String subject; public String status; public String assignee; public LocalDateTime firstRespAt; public LocalDateTime resolvedAt; public Integer slaOk;
}
