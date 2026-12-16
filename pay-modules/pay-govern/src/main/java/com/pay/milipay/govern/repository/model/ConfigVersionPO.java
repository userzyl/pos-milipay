package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("config_version")
public class ConfigVersionPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String configKey; public String layer; public String ownerKey; public String beforeJson; public String afterJson;
 public String approvalNo; public String changedBy; public String changeReason; public Integer rolledBack;
}
