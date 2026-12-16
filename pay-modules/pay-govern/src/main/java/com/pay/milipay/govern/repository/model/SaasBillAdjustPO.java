package com.pay.milipay.govern.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** saas_bill_adjust（07-7 §4.4）：争议只出调整单，不改原账单。 */
@TableName("saas_bill_adjust")
public class SaasBillAdjustPO {
    @TableId(value = "id", type = IdType.AUTO) public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String adjustNo;
    public String tenantId;
    public String billNo;
    public Long amount;
    public String reason;
    public String status;
}
