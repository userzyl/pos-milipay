package com.pay.milipay.trade.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** pay_order 持久化对象（26 T-38）。金额 long 分；状态以 trade.domain.statemachine.PaymentState 为准。 */
@TableName("pay_order")
public class PayOrderPO {
    @TableId(value="id", type=IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String payNo;
    public String outTradeNo;
    public String tenantId;
    public String mchNo;
    public String appId;
    public String scene;
    public String payMode;
    public Long amount;
    public Long paidAmount;
    public Long fee;
    public String channelCode;
    public String channelOrderNo;
    public String sourceId;
    public String status;
    public String channelStatus;
    public Long attributionSnapshotId;
    public String idempotencyKey;
    public LocalDateTime expireAt;
    public LocalDateTime paidAt;
    public LocalDateTime closedAt;
    public String errCode;
    public String subject;
    public String bizType;
    /** §9 拆单/合单业务组号：同一业务单下多张支付单共享。 */
    public String bizNo;

    /** S05：第几次支付尝试（失败/关闭后同单号重付递增）。 */
    public Integer attemptNo;
    public Integer feeRateBp;
    public String settleMode;
    public String extraJson;
}
