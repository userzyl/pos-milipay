package com.pay.milipay.channel.repository.model;

import java.lang.Long;
import java.lang.Integer;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * source_capacity 持久化对象（由已评审 DDL 生成）。
 * 字段与表列一一对应；金额为 long 分、费率为 int bp，禁止 double/BigDecimal 存金额。
 */
@TableName("source_capacity")
public class SourceCapacityPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    /** version */
    public Integer version;

    /** created_at */
    public java.time.LocalDateTime createdAt;

    /** updated_at */
    public java.time.LocalDateTime updatedAt;

    /** created_by */
    public String createdBy;

    /** updated_by */
    public String updatedBy;

    /** trace_id */
    public String traceId;

    /** source_no */
    public String sourceNo;

    /** owner_tenant_id */
    public String ownerTenantId;

    /** single_limit */
    public Long singleLimit;

    /** daily_limit */
    public Long dailyLimit;

    /** monthly_limit */
    public Long monthlyLimit;

    /** tps_limit */
    public Integer tpsLimit;

    /** warn_threshold */
    public Integer warnThreshold;

    /** effective_from：本次限额变更生效时间（§4.3） */
    public LocalDateTime effectiveFrom;

    /** audit_by：操作人 */
    public String auditBy;

    /** audit_no：审批单号 */
    public String auditNo;

    /** temp_limit */
    public Long tempLimit;

    /** temp_expire_at */
    public java.time.LocalDateTime tempExpireAt;

    /** used_today */
    public Long usedToday;

    /** used_month */
    public Long usedMonth;
}
