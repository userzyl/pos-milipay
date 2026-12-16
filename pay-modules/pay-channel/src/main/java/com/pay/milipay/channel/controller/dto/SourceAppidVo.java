package com.pay.milipay.channel.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.channel.repository.model.SourceAppidPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.lang.Integer;
import java.time.LocalDateTime;

/** SourceAppidPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 SourceAppidPO。 */
@Schema(name = "SourceAppidPO")
public class SourceAppidVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String sourceNo;
    public String ownerTenantId;
    public String spAppid;
    public String subAppid;
    public String bindStatus;
    public java.time.LocalDateTime boundAt;

    public static SourceAppidVo of(SourceAppidPO src) {
        if (src == null) {
            return null;
        }
        SourceAppidVo v = new SourceAppidVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.sourceNo = src.sourceNo;
        v.ownerTenantId = src.ownerTenantId;
        v.spAppid = src.spAppid;
        v.subAppid = src.subAppid;
        v.bindStatus = src.bindStatus;
        v.boundAt = src.boundAt;
        return v;
    }

    public static List<SourceAppidVo> ofList(List<SourceAppidPO> src) {
        return src == null ? List.of() : src.stream().map(SourceAppidVo::of).toList();
    }

    public static PageResult<SourceAppidVo> ofPage(PageResult<SourceAppidPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
