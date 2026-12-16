package com.pay.milipay.reverse.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** refund_order（26 T-42）：可退基数=原金额−已退−处理中−预冻结。 */
@TableName("refund_order")
public class RefundOrderPO {
    @TableId(value="id", type=IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String refundNo;
    public String outRefundNo;
    public String payNo;
    public String tenantId;
    public Long amount;
    public Long refundableBefore;
    public Long refundableAfter;
    public Long feeRefund;
    public String reasonCode;
    public String status;
    public String channelRefundNo;
    public String freezeRef;
    public Integer queryCount;
    public LocalDateTime lastQueryAt;
    public Integer manualRequired;
    /** §9.4：失败后按渠道要求重试次数（微信/支付宝沿用原退款单号）。 */
    public Integer retryCount;
    public String appliedBy;
    public String approvedBy;
    public LocalDateTime finishedAt;
}
