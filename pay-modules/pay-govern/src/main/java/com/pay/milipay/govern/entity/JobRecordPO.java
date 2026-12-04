package com.pay.milipay.govern.entity;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("job_record")
public class JobRecordPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String jobNo; public String jobCode; public Integer shardNo; public LocalDateTime plannedAt;
 public LocalDateTime startedAt; public LocalDateTime finishedAt; public Integer totalCnt; public Integer failCnt;
 public Integer costMs; public String status; public String rerunOf;
}
