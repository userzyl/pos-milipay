package com.pay.milipay.channel.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.channel.repository.model.CostVersionPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.lang.Integer;
import java.time.LocalDateTime;

/** CostVersionPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 CostVersionPO。 */
@Schema(name = "CostVersionPO")
public class CostVersionVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String channelCode;
    public String ownerTenantId;
    public String sourceNo;
    public String versionNo;
    public java.time.LocalDateTime effectiveFrom;
    public String itemsJson;
    public String status;
    public String approvedBy;
    public String visibleScope;

    public static CostVersionVo of(CostVersionPO src) {
        if (src == null) {
            return null;
        }
        CostVersionVo v = new CostVersionVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.channelCode = src.channelCode;
        v.ownerTenantId = src.ownerTenantId;
        v.sourceNo = src.sourceNo;
        v.versionNo = src.versionNo;
        v.effectiveFrom = src.effectiveFrom;
        v.itemsJson = src.itemsJson;
        v.status = src.status;
        v.approvedBy = src.approvedBy;
        v.visibleScope = src.visibleScope;
        return v;
    }

    public static List<CostVersionVo> ofList(List<CostVersionPO> src) {
        return src == null ? List.of() : src.stream().map(CostVersionVo::of).toList();
    }

    public static PageResult<CostVersionVo> ofPage(PageResult<CostVersionPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
