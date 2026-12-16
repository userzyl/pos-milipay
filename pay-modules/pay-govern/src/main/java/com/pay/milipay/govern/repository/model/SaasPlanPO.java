package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("saas_plan")
public class SaasPlanPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String planNo; public String planName; public String tier; public Integer quotaTxn; public Integer quotaMch;
 public Integer quotaSource; public String featureJson; public String menuCodes; public String slaLevel; public String supportLevel; public Long price; public String status;
}
