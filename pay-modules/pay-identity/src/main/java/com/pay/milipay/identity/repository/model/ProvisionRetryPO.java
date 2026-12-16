package com.pay.milipay.identity.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** {@code provision_retry}（V58 / §3.11.6）：开通补偿重试。 */
@TableName("provision_retry")
public class ProvisionRetryPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;

    public String businessKey;
    public String scene;
    public String ownerType;
    public String ownerNo;
    public String tenantId;
    public String adminUserNo;
    public String adminLogin;
    public String stepReached;
    public String status;
    public Integer retryCount;
    public String lastError;
    public LocalDateTime nextRetryAt;
}
