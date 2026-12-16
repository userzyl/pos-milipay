package com.pay.milipay.govern.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** {@code tenant_degrade_level}（V59 / §14.2）：租户当前停机档位。 */
@TableName("tenant_degrade_level")
public class TenantDegradeLevelPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;

    public String tenantId;
    /** L0/L1/L2/L3/L4 */
    public String level;
    public Integer overdueDays;
    public String triggerSource;
    public String basis;
    public String confirmedBy;
    public LocalDateTime confirmedAt;
    public LocalDateTime effectiveAt;
}
