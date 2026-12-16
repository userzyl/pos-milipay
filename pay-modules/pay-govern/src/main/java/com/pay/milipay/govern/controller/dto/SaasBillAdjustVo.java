package com.pay.milipay.govern.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.govern.repository.model.SaasBillAdjustPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.time.LocalDateTime;

/** SaasBillAdjustPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 SaasBillAdjustPO。 */
@Schema(name = "SaasBillAdjustPO")
public class SaasBillAdjustVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String adjustNo;
    public String tenantId;
    public String billNo;
    public Long amount;
    public String reason;
    public String status;

    public static SaasBillAdjustVo of(SaasBillAdjustPO src) {
        if (src == null) {
            return null;
        }
        SaasBillAdjustVo v = new SaasBillAdjustVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.adjustNo = src.adjustNo;
        v.tenantId = src.tenantId;
        v.billNo = src.billNo;
        v.amount = src.amount;
        v.reason = src.reason;
        v.status = src.status;
        return v;
    }

    public static List<SaasBillAdjustVo> ofList(List<SaasBillAdjustPO> src) {
        return src == null ? List.of() : src.stream().map(SaasBillAdjustVo::of).toList();
    }

    public static PageResult<SaasBillAdjustVo> ofPage(PageResult<SaasBillAdjustPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
