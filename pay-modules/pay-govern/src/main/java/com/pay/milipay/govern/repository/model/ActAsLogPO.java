package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;

/** act_as_log（平台库，代操作双字段日志 §15.6.1；只读，写入方在代操作链路）。 */
@TableName("act_as_log")
public class ActAsLogPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String operatorId; public String agentTenantId; public String targetTenantId; public String scopeJson;
 public String approvalNo; public LocalDateTime startAt; public LocalDateTime expireAt; public String actionSummary;
}
