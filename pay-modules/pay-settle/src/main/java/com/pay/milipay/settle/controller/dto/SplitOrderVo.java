package com.pay.milipay.settle.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.settle.repository.model.SplitOrderPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** SplitOrderPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 SplitOrderPO。 */
@Schema(name = "SplitOrderPO")
public class SplitOrderVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String splitNo;
    public String outSplitNo;
    public String payNo;
    public String tenantId;
    public String receiverNo;
    public Long amount;
    public Integer ratioBp;
    public Long capSnapshot;
    public String status;
    @com.fasterxml.jackson.annotation.JsonProperty("status_display")
    public String statusDisplay;
    @com.fasterxml.jackson.annotation.JsonProperty("status_display_group")
    public String statusDisplayGroup;
    public String channelSplitNo;
    public String reversedRef;
    public LocalDateTime appliedAt;
    public LocalDateTime finishedAt;

    public static SplitOrderVo of(SplitOrderPO src) {
        if (src == null) {
            return null;
        }
        SplitOrderVo v = new SplitOrderVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.splitNo = src.splitNo;
        v.outSplitNo = src.outSplitNo;
        v.payNo = src.payNo;
        v.tenantId = src.tenantId;
        v.receiverNo = src.receiverNo;
        v.amount = src.amount;
        v.ratioBp = src.ratioBp;
        v.capSnapshot = src.capSnapshot;
        v.status = src.status;
        var display = com.pay.milipay.contracts.dict.BillStatusDisplay.distributionDisplay(
                src.status, src.reversePending != null && src.reversePending == 1,
                src.reverseChannelStatus);
        v.statusDisplay = display.label();
        v.statusDisplayGroup = display.group();
        v.channelSplitNo = src.channelSplitNo;
        v.reversedRef = src.reversedRef;
        v.appliedAt = src.appliedAt;
        v.finishedAt = src.finishedAt;
        return v;
    }

    public static List<SplitOrderVo> ofList(List<SplitOrderPO> src) {
        return src == null ? List.of() : src.stream().map(SplitOrderVo::of).toList();
    }

    public static PageResult<SplitOrderVo> ofPage(PageResult<SplitOrderPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
