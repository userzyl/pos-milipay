package com.pay.milipay.settle.controller.dto;

import com.pay.milipay.settle.repository.model.WithdrawOrderPO;
import java.time.LocalDateTime;
import java.util.List;

/** WithdrawOrderPO 的响应 VO；含 S10 展示映射（status_display）。 */
public class WithdrawOrderVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String withdrawNo;
    public String tenantId;
    public String mchNo;
    public String accountNo;
    public Long amount;
    public String status;
    public String reviewer1;
    public String reviewer2;
    public LocalDateTime submittedAt;
    public LocalDateTime paidAt;
    public Integer failCount;
    public String failReason;
    public Integer manualRequired;
    @com.fasterxml.jackson.annotation.JsonProperty("status_display")
    public String statusDisplay;
    @com.fasterxml.jackson.annotation.JsonProperty("status_display_group")
    public String statusDisplayGroup;

    public static WithdrawOrderVo of(WithdrawOrderPO src) {
        if (src == null) {
            return null;
        }
        WithdrawOrderVo v = new WithdrawOrderVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.withdrawNo = src.withdrawNo;
        v.tenantId = src.tenantId;
        v.mchNo = src.mchNo;
        v.accountNo = src.accountNo;
        v.amount = src.amount;
        v.status = src.status;
        v.reviewer1 = src.reviewer1;
        v.reviewer2 = src.reviewer2;
        v.submittedAt = src.submittedAt;
        v.paidAt = src.paidAt;
        v.failCount = src.failCount;
        v.failReason = src.failReason;
        v.manualRequired = src.manualRequired;
        com.pay.milipay.contracts.dict.BillStatusDisplay.Display display =
                com.pay.milipay.contracts.dict.BillStatusDisplay.withdraw(src.status,
                        src.manualRequired != null && src.manualRequired == 1);
        v.statusDisplay = display.label();
        v.statusDisplayGroup = display.group();
        return v;
    }

    public static List<WithdrawOrderVo> ofList(List<WithdrawOrderPO> src) {
        return src == null ? List.of() : src.stream().map(WithdrawOrderVo::of).toList();
    }
}
