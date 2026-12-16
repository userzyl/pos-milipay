package com.pay.milipay.govern.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** {@code tenant_white_label}（tenant 库 V11 / §3.10）：白标三级配置。 */
@TableName("tenant_white_label")
public class TenantWhiteLabelPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;

    public String tenantId;
    public String level;
    public String ownerNo;
    public String logoUrl;
    public String themeColor;
    public String loginCopy;
    public String helpEntry;
    public String servicePhone;
    public String agreementUrl;
    public String storeName;
    public String receiptTitle;
    public String cashierLogoUrl;
    public String subDomain;
    public String customDomain;
    public String domainVerifyStep;
    public LocalDateTime domainVerifiedAt;
    public Integer enabled;
}
