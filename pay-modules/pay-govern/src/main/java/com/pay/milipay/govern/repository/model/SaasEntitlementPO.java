package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("saas_entitlement")
public class SaasEntitlementPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String entitlementNo; public String tenantId; public String capabilityCode; public String scopeType; public String scopeId;
 public Integer enabled; public Long quotaLimit; public Long quotaUsed; public String quotaPeriod; public String planNo;
 public String source; public LocalDateTime effectiveFrom; public LocalDateTime effectiveTo; public String suspendLevel; public String remark;
}
