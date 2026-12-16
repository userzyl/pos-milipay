package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("tenant_lifecycle")
public class TenantLifecyclePO {
 @TableId(value="id",type=IdType.AUTO) public Long id;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String lifecycleNo; public String tenantId; public String tenantName; public String tenantType;
 public String contactName; public String contactMobile; public Integer accountCount; public String status;
 public LocalDateTime trialStartAt; public LocalDateTime trialEndAt; public LocalDateTime expireAt;
 public LocalDateTime activatedAt;
 public LocalDateTime arrearsSince; public LocalDateTime frozenAt; public LocalDateTime closedAt; public LocalDateTime purgeDueAt;
 public String closeReason; public String onboardChannel; public String ownerStaff; public String planNo; public Integer version; public String remark;
}
