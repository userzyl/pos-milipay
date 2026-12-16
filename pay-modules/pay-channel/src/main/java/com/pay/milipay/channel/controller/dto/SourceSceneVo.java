package com.pay.milipay.channel.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.channel.repository.model.SourceScenePO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.lang.Integer;
import java.time.LocalDateTime;

/** SourceScenePO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 SourceScenePO。 */
@Schema(name = "SourceScenePO")
public class SourceSceneVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String sourceNo;
    public String ownerTenantId;
    public String sceneCode;
    public Integer opened;
    /** §4.3 三态：NONE / APPLIED_PENDING_RECEIPT / OPENED（回执是唯一开通依据）。 */
    public String applyStatus;
    public String receiptNo;
    public java.time.LocalDateTime openedAt;
    public java.time.LocalDateTime expireAt;

    public static SourceSceneVo of(SourceScenePO src) {
        if (src == null) {
            return null;
        }
        SourceSceneVo v = new SourceSceneVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.sourceNo = src.sourceNo;
        v.ownerTenantId = src.ownerTenantId;
        v.sceneCode = src.sceneCode;
        v.opened = src.opened;
        v.applyStatus = src.applyStatus;
        v.receiptNo = src.receiptNo;
        v.openedAt = src.openedAt;
        v.expireAt = src.expireAt;
        return v;
    }

    public static List<SourceSceneVo> ofList(List<SourceScenePO> src) {
        return src == null ? List.of() : src.stream().map(SourceSceneVo::of).toList();
    }

    public static PageResult<SourceSceneVo> ofPage(PageResult<SourceScenePO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
