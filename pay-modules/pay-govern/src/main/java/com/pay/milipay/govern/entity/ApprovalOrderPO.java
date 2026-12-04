package com.pay.milipay.govern.entity;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("approval_order")
public class ApprovalOrderPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String approvalNo; public String bizType; public String refNo; public String tenantId; public Long amount;
 public String status; public String submitter; public Integer currentNode; public LocalDateTime submittedAt; public LocalDateTime finishedAt;
}
