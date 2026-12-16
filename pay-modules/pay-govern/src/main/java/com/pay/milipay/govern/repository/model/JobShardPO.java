package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("job_shard")
public class JobShardPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public Integer shardNo; public String jobCode; public String dimension; public String shardKey; public String status; public String cursor; public LocalDateTime lastAt;
}
