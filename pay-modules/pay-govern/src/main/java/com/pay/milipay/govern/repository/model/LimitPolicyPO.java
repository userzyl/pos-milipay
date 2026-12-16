package com.pay.milipay.govern.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** limit_policy（V18）：监管/渠道两层限额。 */
@TableName("limit_policy")
public class LimitPolicyPO {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String scopeType;
    public String scopeRef;
    public Long singleLimit;
    public Long dailyLimit;
    public Long monthlyLimit;
    public String status;
    public LocalDateTime effectiveFrom;
}
