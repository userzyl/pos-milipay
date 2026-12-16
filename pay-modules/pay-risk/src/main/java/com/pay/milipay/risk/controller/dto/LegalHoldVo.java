package com.pay.milipay.risk.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.risk.repository.model.LegalHoldPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** LegalHoldPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 LegalHoldPO。 */
@Schema(name = "LegalHoldPO")
public class LegalHoldVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String holdNo;
    public String tenantId;
    public String scopeType;
    public String scopeRef;
    public String blockTargets;
    public String reason;
    public String authority;
    public String docRef;
    public java.time.LocalDateTime registeredAt;
    public java.time.LocalDateTime releasedAt;
    public String approver;
    public String status;

    public static LegalHoldVo of(LegalHoldPO src) {
        if (src == null) {
            return null;
        }
        LegalHoldVo v = new LegalHoldVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.holdNo = src.holdNo;
        v.tenantId = src.tenantId;
        v.scopeType = src.scopeType;
        v.scopeRef = src.scopeRef;
        v.blockTargets = src.blockTargets;
        v.reason = src.reason;
        v.authority = src.authority;
        v.docRef = src.docRef;
        v.registeredAt = src.registeredAt;
        v.releasedAt = src.releasedAt;
        v.approver = src.approver;
        v.status = src.status;
        return v;
    }

    public static List<LegalHoldVo> ofList(List<LegalHoldPO> src) {
        return src == null ? List.of() : src.stream().map(LegalHoldVo::of).toList();
    }

    public static PageResult<LegalHoldVo> ofPage(PageResult<LegalHoldPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
