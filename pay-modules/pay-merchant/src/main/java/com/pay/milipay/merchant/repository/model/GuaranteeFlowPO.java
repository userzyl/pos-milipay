package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** guarantee_flow 持久化对象（FIN-09）。 */
@TableName("guarantee_flow")
public class GuaranteeFlowPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String flowNo;
    public String tenantId;
    public String spNo;
    public String bizType;
    public Long amount;
    public Long balanceAfter;
    public String refNo;
    public String approvalNo;
    public String operator;
    public java.time.LocalDateTime occurredAt;
}
