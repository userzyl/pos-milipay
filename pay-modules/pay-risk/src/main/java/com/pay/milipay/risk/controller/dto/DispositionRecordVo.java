package com.pay.milipay.risk.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.risk.repository.model.DispositionRecordPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.time.LocalDateTime;

/** DispositionRecordPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 DispositionRecordPO。 */
@Schema(name = "DispositionRecordPO")
public class DispositionRecordVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String dispositionNo;
    public String tenantId;
    public String mchNo;
    public String operator;
    public String reason;
    public LocalDateTime deadline;
    public String scope;
    public String scopeValue;

    public static DispositionRecordVo of(DispositionRecordPO src) {
        if (src == null) {
            return null;
        }
        DispositionRecordVo v = new DispositionRecordVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.dispositionNo = src.dispositionNo;
        v.tenantId = src.tenantId;
        v.mchNo = src.mchNo;
        v.operator = src.operator;
        v.reason = src.reason;
        v.deadline = src.deadline;
        v.scope = src.scope;
        v.scopeValue = src.scopeValue;
        return v;
    }

    public static List<DispositionRecordVo> ofList(List<DispositionRecordPO> src) {
        return src == null ? List.of() : src.stream().map(DispositionRecordVo::of).toList();
    }

    public static PageResult<DispositionRecordVo> ofPage(PageResult<DispositionRecordPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
