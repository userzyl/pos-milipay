package com.pay.milipay.risk.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.risk.repository.model.RiskListPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** RiskListPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 RiskListPO。 */
@Schema(name = "RiskListPO")
public class RiskListVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String listNo;
    public String listType;
    public String objectType;
    public String objectHash;
    public String objectMask;
    public String scope;
    public String tenantId;
    public String source;
    public java.time.LocalDateTime effectiveFrom;
    public java.time.LocalDateTime expireAt;
    public String status;

    public static RiskListVo of(RiskListPO src) {
        if (src == null) {
            return null;
        }
        RiskListVo v = new RiskListVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.listNo = src.listNo;
        v.listType = src.listType;
        v.objectType = src.objectType;
        v.objectHash = src.objectHash;
        v.objectMask = src.objectMask;
        v.scope = src.scope;
        v.tenantId = src.tenantId;
        v.source = src.source;
        v.effectiveFrom = src.effectiveFrom;
        v.expireAt = src.expireAt;
        v.status = src.status;
        return v;
    }

    public static List<RiskListVo> ofList(List<RiskListPO> src) {
        return src == null ? List.of() : src.stream().map(RiskListVo::of).toList();
    }

    public static PageResult<RiskListVo> ofPage(PageResult<RiskListPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
