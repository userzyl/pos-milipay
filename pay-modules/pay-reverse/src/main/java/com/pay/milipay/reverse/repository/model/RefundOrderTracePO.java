package com.pay.milipay.reverse.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** refund_order_trace（26 T-43）：退款状态只靠轨迹解释。 */
@TableName("refund_order_trace")
public class RefundOrderTracePO {
    @TableId(value="id", type=IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String refundNo;
    public String tenantId;
    public String fromStatus;
    public String toStatus;
    public String source;
    public String reasonCode;
    public String operator;
    public LocalDateTime occurredAt;
}
