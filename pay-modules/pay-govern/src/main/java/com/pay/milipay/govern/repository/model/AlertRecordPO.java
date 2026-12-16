package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("alert_record")
public class AlertRecordPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String alertNo; public String level; public String ruleCode; public String objectRef;
 public LocalDateTime firedAt; public LocalDateTime ackedAt; public LocalDateTime resolvedAt; public String handler; public String notifyChannels;
}
