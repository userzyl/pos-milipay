package com.pay.milipay.govern.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/**
 * {@code tenant_degrade_log}（V59 / §14.2）：停机档位变更记录。
 *
 * <p>第 3114 行要求"每次升降档写一条<b>不可修改</b>记录"，
 * 所以本表只有 insert，没有 update/delete（Mapper 不提供，Repository 不暴露）。</p>
 */
@TableName("tenant_degrade_log")
public class TenantDegradeLogPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public LocalDateTime createdAt;
    public String createdBy;
    public String traceId;

    public String tenantId;
    public String fromLevel;
    public String toLevel;
    public Integer overdueDays;
    /** AUTO（系统自动到 L3）/ MANUAL（升 L4 或人工调整）/ PAYMENT（缴费降档） */
    public String trigger;
    public String basis;
    public String operator;
    public LocalDateTime effectiveAt;
}
