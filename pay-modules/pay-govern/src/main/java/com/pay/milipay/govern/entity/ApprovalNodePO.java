package com.pay.milipay.govern.entity;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("approval_node")
public class ApprovalNodePO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String nodeNo; public String approvalNo; public Integer seq; public String roleCode; public String approver;
 public String decision; public String comment; public LocalDateTime decidedAt;
}
