package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** deactivate_order_item（V56 / §5.5.4）：逐号源的报备去留与存量清单。 */
@TableName("deactivate_order_item")
public class DeactivateOrderItemPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String opNo;
    public String tenantId;
    public String sourceNo;
    public String channelCode;
    public String channelMchNo;
    public String spMchId;
    public String appId;
    public Integer inflightCount;
    public Long inflightAmount;
    public Long unsettledRefund;
    public Long unsettledSplit;
    public Integer openDispute;
    public String reportDecision;
    public LocalDateTime reportDeadline;
    public LocalDateTime reportRevokeAt;
    public String holder;
    public String approver;
    public String approvalNo;
    public String channelReceiptNo;
    public String remark;
}
