package com.pay.milipay.govern.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** {@code tenant_domain_binding}（tenant 库 V11 / §3.10 第 567 行）：域名四步校验。 */
@TableName("tenant_domain_binding")
public class TenantDomainBindingPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;

    public String tenantId;
    public String domain;
    public String domainType;
    public String verifyStep;
    public String ownershipProof;
    public LocalDateTime dnsCheckedAt;
    public LocalDateTime certIssuedAt;
    public LocalDateTime certExpireAt;
    public String reviewedBy;
    public LocalDateTime reviewedAt;
    public String status;
}
