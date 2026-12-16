package com.pay.milipay.govern.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** {@code tenant_signover}（V60 / §5.5.9）：商户转签单。 */
@TableName("tenant_signover")
public class TenantSignoverPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;

    public String signoverNo;
    public String tenantId;
    public String mchNo;
    public String originSpNo;
    public String newSpNo;
    public String newSourceNo;
    public String newSubMchNo;
    public Integer originConfirmed;
    public String originRejectNote;
    public Integer merchantConfirmed;
    public Integer newSpConfirmed;
    public Integer forced;
    public String inFlightOwner;
    public String inFlightNote;
    public String gateSnapshotJson;
    public LocalDateTime historyFrozenAt;
    public String status;
    public LocalDateTime effectiveAt;
    public String approvalNo;
    public String remark;
}