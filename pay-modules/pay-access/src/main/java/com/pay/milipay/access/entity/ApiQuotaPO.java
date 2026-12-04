package com.pay.milipay.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/**
 * api_quota 持久化对象（26 T-95）：按应用限流/日配额档，调整走审批。
 */
@TableName("api_quota")
public class ApiQuotaPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    public Integer version;

    public LocalDateTime createdAt;

    public LocalDateTime updatedAt;

    public String createdBy;

    public String updatedBy;

    public String traceId;

    /** 配额号 */
    public String quotaNo;

    /** 租户 */
    public String tenantId;

    /** 应用 */
    public String appId;

    /** 每秒上限 */
    public Integer qps;

    /** 日调用上限 */
    public Integer dailyLimit;

    /** 突发额度 */
    public Integer burst;

    /** ACTIVE / SUSPENDED */
    public String status;
}
