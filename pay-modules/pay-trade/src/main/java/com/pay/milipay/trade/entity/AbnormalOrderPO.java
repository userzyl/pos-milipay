package com.pay.milipay.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** abnormal_order（26 T-44）：三池异常单，24 小时处置截止。 */
@TableName("abnormal_order")
public class AbnormalOrderPO {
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
    public String poolType;
    public LocalDateTime firstSeenAt;
    public LocalDateTime deadlineAt;
    public Integer queryCount;
    public LocalDateTime lastQueryAt;
    public String status;
    public String handler;
    public String resolution;
    public LocalDateTime closedAt;
}
