package com.pay.milipay.settle.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** payout_order（26 T-57）：双人复核、人工执行、永不自动。 */
@TableName("payout_order")
public class PayoutOrderPO {
    @TableId(value="id", type=IdType.AUTO) public Long id;
    public Integer version; public LocalDateTime createdAt; public LocalDateTime updatedAt;
    public String createdBy; public String updatedBy; public String traceId;
    public String payoutNo; public String settleNo; public String tenantId; public Long amount;
    public String payeeAccountNo;
    /** §10.7：收款户名（回单七要素比对基准）。 */
    public String payeeName;
    public String status; public String reviewer1; public String reviewer2;
    /** F-11：划付账户绑定，用于 in_transit 落账与保全作用域。 */
    public String mchNo; public String accountNo;
    public LocalDateTime submittedAt; public LocalDateTime paidAt;
    public Integer failCount; public String failReason;

    /** S07：失败原因类；RETURNED=退票（不新增状态值）。 */
    public String failureType;

    /** P1-16：转人工处置标志（manual_required）：0=否，1=退票待人工处理。 */
    public Integer manualRequired;

    /** §10.7：归档状态 NONE/PENDING/ARCHIVED 与归档到期（付款成功 + 5 年）。 */
    public String archiveStatus;
    public LocalDateTime archiveDueAt;
}
