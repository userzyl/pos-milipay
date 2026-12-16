package com.pay.milipay.route.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.route.repository.model.DegradeSwitchPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** DegradeSwitchPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 DegradeSwitchPO。 */
@Schema(name = "DegradeSwitchPO")
public class DegradeSwitchVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String switchCode;
    public String scopeType;
    public String scopeValue;
    public String level;
    public String reason;
    public String triggeredBy;
    public java.time.LocalDateTime triggeredAt;
    public java.time.LocalDateTime recoveredAt;
    public String recoverReason;
    public Integer autoRecover;

    public static DegradeSwitchVo of(DegradeSwitchPO src) {
        if (src == null) {
            return null;
        }
        DegradeSwitchVo v = new DegradeSwitchVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.switchCode = src.switchCode;
        v.scopeType = src.scopeType;
        v.scopeValue = src.scopeValue;
        v.level = src.level;
        v.reason = src.reason;
        v.triggeredBy = src.triggeredBy;
        v.triggeredAt = src.triggeredAt;
        v.recoveredAt = src.recoveredAt;
        v.recoverReason = src.recoverReason;
        v.autoRecover = src.autoRecover;
        return v;
    }

    public static List<DegradeSwitchVo> ofList(List<DegradeSwitchPO> src) {
        return src == null ? List.of() : src.stream().map(DegradeSwitchVo::of).toList();
    }

    public static PageResult<DegradeSwitchVo> ofPage(PageResult<DegradeSwitchPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
