package com.pay.milipay.settle.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/**
 * withdraw_order（V105 / §10.4）：提现单。
 * 状态机 DRAFT → REVIEWED（双人复核）→ SUBMITTED（在途）→ PAID / REJECTED，
 * 状态值对齐 payout_order（裁决 2 不新增取值）；只能提可提现余额，不可提冻结与在途。
 */
@TableName("withdraw_order")
public class WithdrawOrderPO {
    @TableId(value="id", type=IdType.AUTO) public Long id;
    public Integer version; public LocalDateTime createdAt; public LocalDateTime updatedAt;
    public String createdBy; public String updatedBy; public String traceId;
    public String withdrawNo; public String tenantId; public String mchNo; public String accountNo;
    public Long amount; public String status; public String reviewer1; public String reviewer2;
    public LocalDateTime submittedAt; public LocalDateTime paidAt;
    public Integer failCount; public String failReason;

    /** V105：转人工处置标志（重试 ≥3 次转人工）：0=否，1=待人工处理。 */
    public Integer manualRequired;
}
