package com.pay.milipay.settle.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** settle_order（26 T-56）：结算四减项不可漏。 */
@TableName("settle_order")
public class SettleOrderPO {
    @TableId(value="id", type=IdType.AUTO) public Long id;
    public Integer version; public LocalDateTime createdAt; public LocalDateTime updatedAt;
    public String createdBy; public String updatedBy; public String traceId;
    public String settleNo; public String tenantId; public String period; public String cycle;
    public Long gross; public Long fee; public Long refundAmt; public Long adjustAmt; public Long net;
    public Long disputeFrozen; public Long arrearsDeduction; public String status;
    public LocalDateTime calcAt; public String confirmedBy; public LocalDateTime paidAt;
}
