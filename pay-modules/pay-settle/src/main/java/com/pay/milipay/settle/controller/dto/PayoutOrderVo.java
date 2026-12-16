package com.pay.milipay.settle.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.settle.repository.model.PayoutOrderPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.time.LocalDateTime;

/** PayoutOrderPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 PayoutOrderPO。 */
@Schema(name = "PayoutOrderPO")
public class PayoutOrderVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String payoutNo;
    public String settleNo;
    public String tenantId;
    public Long amount;
    public String payeeAccountNo;
    public String status;
    public String reviewer1;
    public String reviewer2;
    public String mchNo;
    public String accountNo;
    public LocalDateTime submittedAt;
    public LocalDateTime paidAt;
    public Integer failCount;
    public String failReason;
    /** S07：RETURNED=退票。 */
    public String failureType;
    /** P1-16：0=否，1=退票待人工处理。 */
    public Integer manualRequired;
    /** S10/S07：展示用。 */
    @com.fasterxml.jackson.annotation.JsonProperty("status_display")
    public String statusDisplay;
    @com.fasterxml.jackson.annotation.JsonProperty("status_display_group")
    public String statusDisplayGroup;

    public static PayoutOrderVo of(PayoutOrderPO src) {
        if (src == null) {
            return null;
        }
        PayoutOrderVo v = new PayoutOrderVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.payoutNo = src.payoutNo;
        v.settleNo = src.settleNo;
        v.tenantId = src.tenantId;
        v.amount = src.amount;
        v.payeeAccountNo = src.payeeAccountNo;
        v.status = src.status;
        v.reviewer1 = src.reviewer1;
        v.reviewer2 = src.reviewer2;
        v.mchNo = src.mchNo;
        v.accountNo = src.accountNo;
        v.submittedAt = src.submittedAt;
        v.paidAt = src.paidAt;
        v.failCount = src.failCount;
        v.failReason = src.failReason;
        v.failureType = src.failureType;
        v.manualRequired = src.manualRequired;
        com.pay.milipay.contracts.dict.BillStatusDisplay.Display display =
                com.pay.milipay.contracts.dict.BillStatusDisplay.payout(src.status,
                        src.failureType, src.manualRequired != null && src.manualRequired == 1);
        v.statusDisplay = display.label();
        v.statusDisplayGroup = display.group();
        return v;
    }

    public static List<PayoutOrderVo> ofList(List<PayoutOrderPO> src) {
        return src == null ? List.of() : src.stream().map(PayoutOrderVo::of).toList();
    }

    public static PageResult<PayoutOrderVo> ofPage(PageResult<PayoutOrderPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
