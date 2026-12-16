package com.pay.milipay.govern.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.govern.repository.model.AlertRecordPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** AlertRecordPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 AlertRecordPO。 */
@Schema(name = "AlertRecordPO")
public class AlertRecordVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String alertNo;
    public String level;
    public String ruleCode;
    public String objectRef;
    public LocalDateTime firedAt;
    public LocalDateTime ackedAt;
    public LocalDateTime resolvedAt;
    public String handler;
    public String notifyChannels;

    public static AlertRecordVo of(AlertRecordPO src) {
        if (src == null) {
            return null;
        }
        AlertRecordVo v = new AlertRecordVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.alertNo = src.alertNo;
        v.level = src.level;
        v.ruleCode = src.ruleCode;
        v.objectRef = src.objectRef;
        v.firedAt = src.firedAt;
        v.ackedAt = src.ackedAt;
        v.resolvedAt = src.resolvedAt;
        v.handler = src.handler;
        v.notifyChannels = src.notifyChannels;
        return v;
    }

    public static List<AlertRecordVo> ofList(List<AlertRecordPO> src) {
        return src == null ? List.of() : src.stream().map(AlertRecordVo::of).toList();
    }

    public static PageResult<AlertRecordVo> ofPage(PageResult<AlertRecordPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
