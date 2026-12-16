package com.pay.milipay.reverse.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** idempotency_record（V1 / V52）：退款按 out_refund_no 幂等，无商户维度（mch_no = ''）。 */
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

    /** 退款无商户维度，固定为空串（V52 唯一键含该列）。 */
    public String mchNo;

    public String requestHash;

    /** 首次请求快照，永不覆盖（V52）。 */
    public String requestSnapshotJson;

    public String responseStatus;
    public String responseJson;
    public LocalDateTime expireAt;
    public Integer hitCount;
}
