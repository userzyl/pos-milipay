package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;

/**
 * security_event_log（V103 / S09 / §15.6.1）：安全事件日志——越权、验签失败、
 * 异常登录、密钥访问；只增不改。
 */
@TableName("security_event_log")
public class SecurityEventLogPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String eventType; public String level; public String subject; public String tenantId; public String summary;
}
