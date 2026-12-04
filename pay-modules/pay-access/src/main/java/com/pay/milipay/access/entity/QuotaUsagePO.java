package com.pay.milipay.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * quota_usage 持久化对象（26 T-96）：按自然日（UTC+8）聚合用量，超限次数单独计。
 */
@TableName("quota_usage")
public class QuotaUsagePO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    public Integer version;

    public LocalDateTime createdAt;

    public LocalDateTime updatedAt;

    public String createdBy;

    public String updatedBy;

    public String traceId;

    /** 记录号 */
    public String usageNo;

    /** 应用 */
    public String appId;

    /** 租户 */
    public String tenantId;

    /** 统计日（UTC+8 自然日） */
    public LocalDate statDate;

    /** 已用调用数 */
    public Integer used;

    /** 超限拒绝次数 */
    public Integer overLimitCnt;
}
