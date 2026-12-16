package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;

/** view_as_log（平台库，只看模式日志 §15.6.1；只读，写入方在 view-as 链路）。 */
@TableName("view_as_log")
public class ViewAsLogPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String operatorId; public String targetTenantId; public String targetRole;
 public LocalDateTime startAt; public LocalDateTime endAt; public String reason; public String actionsJson;
}
