package com.pay.milipay.govern.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.govern.repository.model.SaasBillPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** SaasBillPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 SaasBillPO。 */
@Schema(name = "SaasBillPO")
public class SaasBillVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String billNo;
    public String tenantId;
    public String period;
    public String planNo;
    public Long amount;
    public Long discount;
    public Long payable;
    public String status;
    public LocalDateTime dueAt;
    public LocalDateTime paidAt;

    public static SaasBillVo of(SaasBillPO src) {
        if (src == null) {
            return null;
        }
        SaasBillVo v = new SaasBillVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.billNo = src.billNo;
        v.tenantId = src.tenantId;
        v.period = src.period;
        v.planNo = src.planNo;
        v.amount = src.amount;
        v.discount = src.discount;
        v.payable = src.payable;
        v.status = src.status;
        v.dueAt = src.dueAt;
        v.paidAt = src.paidAt;
        return v;
    }

    public static List<SaasBillVo> ofList(List<SaasBillPO> src) {
        return src == null ? List.of() : src.stream().map(SaasBillVo::of).toList();
    }

    public static PageResult<SaasBillVo> ofPage(PageResult<SaasBillPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
