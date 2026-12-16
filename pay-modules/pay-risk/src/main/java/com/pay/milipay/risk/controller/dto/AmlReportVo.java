package com.pay.milipay.risk.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.risk.repository.model.AmlReportPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** AmlReportPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 AmlReportPO。 */
@Schema(name = "AmlReportPO")
public class AmlReportVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String reportNo;
    public String tenantId;
    public String mchNo;
    public String reportType;
    public Long amount;
    public String txRefs;
    public String receiver;
    public java.time.LocalDateTime submittedAt;
    public String status;

    public static AmlReportVo of(AmlReportPO src) {
        if (src == null) {
            return null;
        }
        AmlReportVo v = new AmlReportVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.reportNo = src.reportNo;
        v.tenantId = src.tenantId;
        v.mchNo = src.mchNo;
        v.reportType = src.reportType;
        v.amount = src.amount;
        v.txRefs = src.txRefs;
        v.receiver = src.receiver;
        v.submittedAt = src.submittedAt;
        v.status = src.status;
        return v;
    }

    public static List<AmlReportVo> ofList(List<AmlReportPO> src) {
        return src == null ? List.of() : src.stream().map(AmlReportVo::of).toList();
    }

    public static PageResult<AmlReportVo> ofPage(PageResult<AmlReportPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
