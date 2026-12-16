package com.pay.milipay.settle.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** settle_order（26 T-56）：17T §6 五项口径（手续费/退款/已分账/罚没与抵扣）。 */
@TableName("settle_order")
public class SettleOrderPO {
    @TableId(value="id", type=IdType.AUTO) public Long id;
    public Integer version; public LocalDateTime createdAt; public LocalDateTime updatedAt;
    public String createdBy; public String updatedBy; public String traceId;
    public String settleNo; public String tenantId;
    /** F05：商户维度。 */
    public String mchNo;
    public String period; public String cycle;
    public Long gross; public Long fee; public Long refundAmt; public Long adjustAmt; public Long net;
    /** 已分账出账额（V12 新增），参与结算公式。 */
    public Long splitAmount;
    /** 罚没与抵扣（含欠费），参与结算公式。 */
    public Long penaltyAndArrears;
    /** 历史列：争议冻结不在公式内；保留只为兼容旧数据。 */
    public Long disputeFrozen; public Long arrearsDeduction; public String status;
    public LocalDateTime calcAt; public String confirmedBy; public LocalDateTime paidAt;
}
