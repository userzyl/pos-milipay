package com.pay.milipay.settle.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.settle.repository.model.ProfitOrderPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** ProfitOrderPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 ProfitOrderPO。 */
@Schema(name = "ProfitOrderPO")
public class ProfitOrderVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String profitNo;
    public String tenantId;
    public String period;
    public String spNo;
    public Integer agentLevel;
    public Long baseAmount;
    public Integer rateBp;
    public Long amount;
    public String ruleVersion;
    public Integer sumCheck;
    public String status;
    @com.fasterxml.jackson.annotation.JsonProperty("status_display")
    public String statusDisplay;
    @com.fasterxml.jackson.annotation.JsonProperty("status_display_group")
    public String statusDisplayGroup;
    public String confirmedBy;
    public LocalDateTime confirmedAt;

    public static ProfitOrderVo of(ProfitOrderPO src) {
        if (src == null) {
            return null;
        }
        ProfitOrderVo v = new ProfitOrderVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.profitNo = src.profitNo;
        v.tenantId = src.tenantId;
        v.period = src.period;
        v.spNo = src.spNo;
        v.agentLevel = src.agentLevel;
        v.baseAmount = src.baseAmount;
        v.rateBp = src.rateBp;
        v.amount = src.amount;
        v.ruleVersion = src.ruleVersion;
        v.sumCheck = src.sumCheck;
        v.status = src.status;
        var display = com.pay.milipay.contracts.dict.BillStatusDisplay.profit(src.status, null);
        v.statusDisplay = display.label();
        v.statusDisplayGroup = display.group();
        v.confirmedBy = src.confirmedBy;
        v.confirmedAt = src.confirmedAt;
        return v;
    }

    public static List<ProfitOrderVo> ofList(List<ProfitOrderPO> src) {
        return src == null ? List.of() : src.stream().map(ProfitOrderVo::of).toList();
    }

    public static PageResult<ProfitOrderVo> ofPage(PageResult<ProfitOrderPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
