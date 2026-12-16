package com.pay.milipay.govern.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.govern.repository.model.SaasEntitlementPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** SaasEntitlementPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 SaasEntitlementPO。 */
@Schema(name = "SaasEntitlementPO")
public class SaasEntitlementVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String entitlementNo;
    public String tenantId;
    public String capabilityCode;
    public String scopeType;
    public String scopeId;
    public Integer enabled;
    public Long quotaLimit;
    public Long quotaUsed;
    public String quotaPeriod;
    public String planNo;
    public String source;
    public LocalDateTime effectiveFrom;
    public LocalDateTime effectiveTo;
    public String suspendLevel;
    public String remark;

    public static SaasEntitlementVo of(SaasEntitlementPO src) {
        if (src == null) {
            return null;
        }
        SaasEntitlementVo v = new SaasEntitlementVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.entitlementNo = src.entitlementNo;
        v.tenantId = src.tenantId;
        v.capabilityCode = src.capabilityCode;
        v.scopeType = src.scopeType;
        v.scopeId = src.scopeId;
        v.enabled = src.enabled;
        v.quotaLimit = src.quotaLimit;
        v.quotaUsed = src.quotaUsed;
        v.quotaPeriod = src.quotaPeriod;
        v.planNo = src.planNo;
        v.source = src.source;
        v.effectiveFrom = src.effectiveFrom;
        v.effectiveTo = src.effectiveTo;
        v.suspendLevel = src.suspendLevel;
        v.remark = src.remark;
        return v;
    }

    public static List<SaasEntitlementVo> ofList(List<SaasEntitlementPO> src) {
        return src == null ? List.of() : src.stream().map(SaasEntitlementVo::of).toList();
    }

    public static PageResult<SaasEntitlementVo> ofPage(PageResult<SaasEntitlementPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
