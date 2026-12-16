package com.pay.milipay.govern.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.govern.repository.model.SaasSubscriptionPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** SaasSubscriptionPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 SaasSubscriptionPO。 */
@Schema(name = "SaasSubscriptionPO")
public class SaasSubscriptionVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String subNo;
    public String tenantId;
    public String planNo;
    public LocalDateTime startAt;
    public LocalDateTime endAt;
    public String changeType;
    public LocalDateTime effectiveAt;
    public String status;

    public static SaasSubscriptionVo of(SaasSubscriptionPO src) {
        if (src == null) {
            return null;
        }
        SaasSubscriptionVo v = new SaasSubscriptionVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.subNo = src.subNo;
        v.tenantId = src.tenantId;
        v.planNo = src.planNo;
        v.startAt = src.startAt;
        v.endAt = src.endAt;
        v.changeType = src.changeType;
        v.effectiveAt = src.effectiveAt;
        v.status = src.status;
        return v;
    }

    public static List<SaasSubscriptionVo> ofList(List<SaasSubscriptionPO> src) {
        return src == null ? List.of() : src.stream().map(SaasSubscriptionVo::of).toList();
    }

    public static PageResult<SaasSubscriptionVo> ofPage(PageResult<SaasSubscriptionPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
