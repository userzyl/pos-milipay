package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("approval_node")
public class ApprovalNodePO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String nodeNo; public String approvalNo; public Integer seq; public String roleCode; public String approver;
 public String decision; public String comment; public LocalDateTime decidedAt;
 // V64（B-25 / §15.1 第 3213 行）：节点停留 4h 升级所需字段
 public LocalDateTime enteredAt; public LocalDateTime escalatedAt; public String escalateTo;
}
