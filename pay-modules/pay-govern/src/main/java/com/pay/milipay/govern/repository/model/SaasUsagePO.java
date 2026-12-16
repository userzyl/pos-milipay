package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("saas_usage")
public class SaasUsagePO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String usageNo; public String tenantId; public String period; public String metric;
 public Long qty; public Long billableQty; public String ruleVersion; public String traceRef;
}
