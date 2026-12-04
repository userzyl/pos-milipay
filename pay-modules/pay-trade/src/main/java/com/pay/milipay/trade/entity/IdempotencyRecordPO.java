package com.pay.milipay.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** idempotency_record（26 V1）：同键同参返回首次快照，同键异参拒绝。 */
@TableName("idempotency_record")
public class IdempotencyRecordPO {
    @TableId(value="id", type=IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String tenantId;
    public String idempotencyKey;
    public String bizType;
    public String requestHash;
    public String responseStatus;
    public String responseJson;
    public LocalDateTime expireAt;
    public Integer hitCount;
}
