package com.pay.milipay.reverse.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** idempotency_record（V1）：退款按 out_refund_no 幂等。 */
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
