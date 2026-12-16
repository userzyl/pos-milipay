package com.pay.milipay.channel.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.channel.repository.model.SourceHealthPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.lang.Integer;
import java.time.LocalDateTime;
import java.math.BigDecimal;

/** SourceHealthPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 SourceHealthPO。 */
@Schema(name = "SourceHealthPO")
public class SourceHealthVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String sourceNo;
    public String ownerTenantId;
    public java.time.LocalDate statDate;
    public Integer sampleCnt;
    public java.math.BigDecimal successRate;
    public Integer avgCostMs;
    public String failTop5Json;
    public java.math.BigDecimal unknownRatio;
    public Integer quotaWarn;

    public static SourceHealthVo of(SourceHealthPO src) {
        if (src == null) {
            return null;
        }
        SourceHealthVo v = new SourceHealthVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.sourceNo = src.sourceNo;
        v.ownerTenantId = src.ownerTenantId;
        v.statDate = src.statDate;
        v.sampleCnt = src.sampleCnt;
        v.successRate = src.successRate;
        v.avgCostMs = src.avgCostMs;
        v.failTop5Json = src.failTop5Json;
        v.unknownRatio = src.unknownRatio;
        v.quotaWarn = src.quotaWarn;
        return v;
    }

    public static List<SourceHealthVo> ofList(List<SourceHealthPO> src) {
        return src == null ? List.of() : src.stream().map(SourceHealthVo::of).toList();
    }

    public static PageResult<SourceHealthVo> ofPage(PageResult<SourceHealthPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
