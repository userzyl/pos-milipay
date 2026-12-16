package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("saas_bill")
public class SaasBillPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String billNo; public String tenantId; public String period; public String planNo;
 public Long amount; public Long discount; public Long payable; public String status; public LocalDateTime dueAt; public LocalDateTime paidAt;
}
