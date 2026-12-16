package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("job_record")
public class JobRecordPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String jobNo; public String jobCode; public Integer shardNo; public LocalDateTime plannedAt;
 public LocalDateTime startedAt; public LocalDateTime finishedAt; public Integer totalCnt; public Integer failCnt;
 public Integer costMs; public String status; public String rerunOf;
 // V103（S09 / §15.4.3）：操作人、触发方式、失败原因、重跑计数
 public String operator; public String triggerType; public String failReason; public Integer rerunCount;
 // V20261213300000：任务执行日志资金类检索字段（§15.6.1）
 public String tenantId; public String batchNo; public String bizNo; public Long amount;
}
