package com.pay.milipay.settle.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.settle.repository.model.ProfitBillPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** ProfitBillPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 ProfitBillPO。 */
@Schema(name = "ProfitBillPO")
public class ProfitBillVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String billNo;
    public String profitNo;
    public String tenantId;
    public Long amount;
    public String payChannel;
    public String status;
    @com.fasterxml.jackson.annotation.JsonProperty("status_display")
    public String statusDisplay;
    @com.fasterxml.jackson.annotation.JsonProperty("status_display_group")
    public String statusDisplayGroup;
    public LocalDateTime paidAt;
    public String failReason;
    public String voucherNo;

    public static ProfitBillVo of(ProfitBillPO src) {
        if (src == null) {
            return null;
        }
        ProfitBillVo v = new ProfitBillVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.billNo = src.billNo;
        v.profitNo = src.profitNo;
        v.tenantId = src.tenantId;
        v.amount = src.amount;
        v.payChannel = src.payChannel;
        v.status = src.status;
        var display = com.pay.milipay.contracts.dict.BillStatusDisplay.profit(src.status,
                src.payChannel);
        v.statusDisplay = display.label();
        v.statusDisplayGroup = display.group();
        v.paidAt = src.paidAt;
        v.failReason = src.failReason;
        v.voucherNo = src.voucherNo;
        return v;
    }

    public static List<ProfitBillVo> ofList(List<ProfitBillPO> src) {
        return src == null ? List.of() : src.stream().map(ProfitBillVo::of).toList();
    }

    public static PageResult<ProfitBillVo> ofPage(PageResult<ProfitBillPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
