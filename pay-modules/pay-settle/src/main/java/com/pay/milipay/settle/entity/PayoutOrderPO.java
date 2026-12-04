package com.pay.milipay.settle.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** payout_order（26 T-57）：双人复核、人工执行、永不自动。 */
@TableName("payout_order")
public class PayoutOrderPO {
    @TableId(value="id", type=IdType.AUTO) public Long id;
    public Integer version; public LocalDateTime createdAt; public LocalDateTime updatedAt;
    public String createdBy; public String updatedBy; public String traceId;
    public String payoutNo; public String settleNo; public String tenantId; public Long amount;
    public String payeeAccountNo; public String status; public String reviewer1; public String reviewer2;
    public LocalDateTime submittedAt; public LocalDateTime paidAt;
    public Integer failCount; public String failReason;
}
