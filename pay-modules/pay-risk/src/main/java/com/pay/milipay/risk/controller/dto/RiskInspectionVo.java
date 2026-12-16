package com.pay.milipay.risk.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.risk.repository.model.RiskInspectionPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** RiskInspectionPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 RiskInspectionPO。 */
@Schema(name = "RiskInspectionPO")
public class RiskInspectionVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String inspectNo;
    public String tenantId;
    public String mchNo;
    public String inspectType;
    public String triggerRef;
    public String result;
    public String findings;
    public String inspector;
    public java.time.LocalDateTime inspectedAt;
    public java.time.LocalDateTime nextAt;

    public static RiskInspectionVo of(RiskInspectionPO src) {
        if (src == null) {
            return null;
        }
        RiskInspectionVo v = new RiskInspectionVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.inspectNo = src.inspectNo;
        v.tenantId = src.tenantId;
        v.mchNo = src.mchNo;
        v.inspectType = src.inspectType;
        v.triggerRef = src.triggerRef;
        v.result = src.result;
        v.findings = src.findings;
        v.inspector = src.inspector;
        v.inspectedAt = src.inspectedAt;
        v.nextAt = src.nextAt;
        return v;
    }

    public static List<RiskInspectionVo> ofList(List<RiskInspectionPO> src) {
        return src == null ? List.of() : src.stream().map(RiskInspectionVo::of).toList();
    }

    public static PageResult<RiskInspectionVo> ofPage(PageResult<RiskInspectionPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
