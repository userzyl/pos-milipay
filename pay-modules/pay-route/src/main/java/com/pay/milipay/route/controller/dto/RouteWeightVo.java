package com.pay.milipay.route.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.route.repository.model.RouteWeightPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** RouteWeightPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 RouteWeightPO。 */
@Schema(name = "RouteWeightPO")
public class RouteWeightVo {

    public Long id;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String sourceNo;
    public Integer weight;
    public String version;
    public java.time.LocalDateTime effectiveFrom;
    public String status;

    public static RouteWeightVo of(RouteWeightPO src) {
        if (src == null) {
            return null;
        }
        RouteWeightVo v = new RouteWeightVo();
        v.id = src.id;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.sourceNo = src.sourceNo;
        v.weight = src.weight;
        v.version = src.version;
        v.effectiveFrom = src.effectiveFrom;
        v.status = src.status;
        return v;
    }

    public static List<RouteWeightVo> ofList(List<RouteWeightPO> src) {
        return src == null ? List.of() : src.stream().map(RouteWeightVo::of).toList();
    }

    public static PageResult<RouteWeightVo> ofPage(PageResult<RouteWeightPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
