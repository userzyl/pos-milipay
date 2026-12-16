package com.pay.milipay.govern.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** job_definition（V53 / §15.4.2）：任务定义持久化。 */
@TableName("job_definition")
public class JobDefinitionPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String jobCode;
    public String jobName;
    public String category;
    public Integer financial;
    public String dimension;
    public String cronExpr;
    public Integer timeoutSeconds;
    public Integer retryTimes;
    public Integer retryBackoffSeconds;
    public String alarmGroup;
    public String handbookUrl;
    public String owner;
    public String status;
    public String exclusiveDuty;
    public String remark;
}
