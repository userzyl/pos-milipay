package com.pay.milipay.channel.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.channel.repository.model.SourceCapacityPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.lang.Long;
import java.lang.Integer;
import java.time.LocalDateTime;

/** SourceCapacityPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 SourceCapacityPO。 */
@Schema(name = "SourceCapacityPO")
public class SourceCapacityVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String sourceNo;
    public String ownerTenantId;
    public Long singleLimit;
    public Long dailyLimit;
    public Long monthlyLimit;
    public Integer tpsLimit;
    public Integer warnThreshold;
    public java.time.LocalDateTime effectiveFrom;
    public String auditBy;
    public String auditNo;
    public Long tempLimit;
    public java.time.LocalDateTime tempExpireAt;
    public Long usedToday;
    public Long usedMonth;

    public static SourceCapacityVo of(SourceCapacityPO src) {
        if (src == null) {
            return null;
        }
        SourceCapacityVo v = new SourceCapacityVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.sourceNo = src.sourceNo;
        v.ownerTenantId = src.ownerTenantId;
        v.singleLimit = src.singleLimit;
        v.dailyLimit = src.dailyLimit;
        v.monthlyLimit = src.monthlyLimit;
        v.tpsLimit = src.tpsLimit;
        v.warnThreshold = src.warnThreshold;
        v.effectiveFrom = src.effectiveFrom;
        v.auditBy = src.auditBy;
        v.auditNo = src.auditNo;
        v.tempLimit = src.tempLimit;
        v.tempExpireAt = src.tempExpireAt;
        v.usedToday = src.usedToday;
        v.usedMonth = src.usedMonth;
        return v;
    }

    public static List<SourceCapacityVo> ofList(List<SourceCapacityPO> src) {
        return src == null ? List.of() : src.stream().map(SourceCapacityVo::of).toList();
    }

    public static PageResult<SourceCapacityVo> ofPage(PageResult<SourceCapacityPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
