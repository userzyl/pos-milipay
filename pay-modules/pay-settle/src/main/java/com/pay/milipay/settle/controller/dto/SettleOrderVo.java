package com.pay.milipay.settle.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.settle.repository.model.SettleOrderPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.time.LocalDateTime;

/** SettleOrderPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 SettleOrderPO。 */
@Schema(name = "SettleOrderPO")
public class SettleOrderVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String settleNo;
    public String tenantId;
    public String period;
    public String cycle;
    public Long gross;
    public Long fee;
    public Long refundAmt;
    public Long adjustAmt;
    public Long net;
    public Long splitAmount;
    public Long penaltyAndArrears;
    public Long disputeFrozen;
    public Long arrearsDeduction;
    public String status;
    /** S10：展示用（导出 CSV 不包含这两列）。 */
    @com.fasterxml.jackson.annotation.JsonProperty("status_display")
    public String statusDisplay;
    @com.fasterxml.jackson.annotation.JsonProperty("status_display_group")
    public String statusDisplayGroup;
    public LocalDateTime calcAt;
    public String confirmedBy;
    public LocalDateTime paidAt;

    public static SettleOrderVo of(SettleOrderPO src) {
        if (src == null) {
            return null;
        }
        SettleOrderVo v = new SettleOrderVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.settleNo = src.settleNo;
        v.tenantId = src.tenantId;
        v.period = src.period;
        v.cycle = src.cycle;
        v.gross = src.gross;
        v.fee = src.fee;
        v.refundAmt = src.refundAmt;
        v.adjustAmt = src.adjustAmt;
        v.net = src.net;
        v.splitAmount = src.splitAmount;
        v.penaltyAndArrears = src.penaltyAndArrears;
        v.disputeFrozen = src.disputeFrozen;
        v.arrearsDeduction = src.arrearsDeduction;
        v.status = src.status;
        com.pay.milipay.contracts.dict.BillStatusDisplay.Display display =
                com.pay.milipay.contracts.dict.BillStatusDisplay.settle(src.status);
        v.statusDisplay = display.label();
        v.statusDisplayGroup = display.group();
        v.calcAt = src.calcAt;
        v.confirmedBy = src.confirmedBy;
        v.paidAt = src.paidAt;
        return v;
    }

    public static List<SettleOrderVo> ofList(List<SettleOrderPO> src) {
        return src == null ? List.of() : src.stream().map(SettleOrderVo::of).toList();
    }

    public static PageResult<SettleOrderVo> ofPage(PageResult<SettleOrderPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
