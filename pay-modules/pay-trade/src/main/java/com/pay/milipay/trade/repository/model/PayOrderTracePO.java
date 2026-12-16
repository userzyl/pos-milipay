package com.pay.milipay.trade.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** pay_order_trace（26 T-39）：状态只靠轨迹解释，只增不改。 */
@TableName("pay_order_trace")
public class PayOrderTracePO {
    @TableId(value="id", type=IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String payNo;
    public String tenantId;
    public String fromStatus;
    public String toStatus;
    public String source;
    public String reasonCode;
    public String channelStatus;
    public String operator;
    public LocalDateTime occurredAt;
}
