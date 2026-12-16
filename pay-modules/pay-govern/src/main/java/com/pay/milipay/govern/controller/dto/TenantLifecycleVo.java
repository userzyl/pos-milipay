package com.pay.milipay.govern.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.govern.repository.model.TenantLifecyclePO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** TenantLifecyclePO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 TenantLifecyclePO。 */
@Schema(name = "TenantLifecyclePO")
public class TenantLifecycleVo {

    public Long id;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String lifecycleNo;
    public String tenantId;
    public String tenantName;
    public String tenantType;
    public String contactName;
    public String contactMobile;
    public Integer accountCount;
    public String status;
    public LocalDateTime trialStartAt;
    public LocalDateTime trialEndAt;
    public LocalDateTime expireAt;
    public LocalDateTime activatedAt;
    public LocalDateTime arrearsSince;
    public LocalDateTime frozenAt;
    public LocalDateTime closedAt;
    public LocalDateTime purgeDueAt;
    public String closeReason;
    public String onboardChannel;
    public String ownerStaff;
    public String planNo;
    public Integer version;
    public String remark;

    public static TenantLifecycleVo of(TenantLifecyclePO src) {
        if (src == null) {
            return null;
        }
        TenantLifecycleVo v = new TenantLifecycleVo();
        v.id = src.id;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.lifecycleNo = src.lifecycleNo;
        v.tenantId = src.tenantId;
        v.tenantName = src.tenantName;
        v.tenantType = src.tenantType;
        v.contactName = src.contactName;
        v.contactMobile = src.contactMobile;
        v.accountCount = src.accountCount;
        v.status = src.status;
        v.trialStartAt = src.trialStartAt;
        v.trialEndAt = src.trialEndAt;
        v.expireAt = src.expireAt;
        v.activatedAt = src.activatedAt;
        v.arrearsSince = src.arrearsSince;
        v.frozenAt = src.frozenAt;
        v.closedAt = src.closedAt;
        v.purgeDueAt = src.purgeDueAt;
        v.closeReason = src.closeReason;
        v.onboardChannel = src.onboardChannel;
        v.ownerStaff = src.ownerStaff;
        v.planNo = src.planNo;
        v.version = src.version;
        v.remark = src.remark;
        return v;
    }

    public static List<TenantLifecycleVo> ofList(List<TenantLifecyclePO> src) {
        return src == null ? List.of() : src.stream().map(TenantLifecycleVo::of).toList();
    }

    public static PageResult<TenantLifecycleVo> ofPage(PageResult<TenantLifecyclePO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
