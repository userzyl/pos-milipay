package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("saas_subscription")
public class SaasSubscriptionPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String subNo; public String tenantId; public String planNo; public LocalDateTime startAt; public LocalDateTime endAt;
 public String changeType; public LocalDateTime effectiveAt; public String status;
}
