package com.pay.milipay.trade.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** idempotency_record（26 V1 / V52）：同键同参返回首次快照，同键异参拒绝。 */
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

    /** 商户号；键的一部分（§9.2：幂等键 = 商户订单号 + 商户）。无商户维度为空串。 */
    public String mchNo;

    public String requestHash;

    /** 首次请求快照，永不覆盖；终态失败/关闭且无成功视图时重放返回它（P1-13 后仅兜底失败终态）。 */
    public String requestSnapshotJson;

    /** 首次业务结果状态，不随渠道回写变化。 */
    public String responseStatus;

    /**
     * 最新响应快照；成功收敛点写入的 SUCCESS 视图会定格（成功只收敛一次），
     * 命中已成功单的重放返回它（P1-13），不再返回渠道调用前的请求快照。
     */
    public String responseJson;

    public LocalDateTime expireAt;
    public Integer hitCount;

    /** S05：最新尝试序号与最新支付单号。 */
    public Integer attemptNo;
    public String latestPayNo;
}
