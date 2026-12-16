package com.pay.milipay.risk.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.risk.repository.model.RiskLevelPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** RiskLevelPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 RiskLevelPO。 */
@Schema(name = "RiskLevelPO")
public class RiskLevelVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String levelNo;
    public String tenantId;
    public String mchNo;
    public String level;
    public String changedFrom;
    public Integer score;
    public String basis;
    public String operator;
    public java.time.LocalDateTime changedAt;

    public static RiskLevelVo of(RiskLevelPO src) {
        if (src == null) {
            return null;
        }
        RiskLevelVo v = new RiskLevelVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.levelNo = src.levelNo;
        v.tenantId = src.tenantId;
        v.mchNo = src.mchNo;
        v.level = src.level;
        v.changedFrom = src.changedFrom;
        v.score = src.score;
        v.basis = src.basis;
        v.operator = src.operator;
        v.changedAt = src.changedAt;
        return v;
    }

    public static List<RiskLevelVo> ofList(List<RiskLevelPO> src) {
        return src == null ? List.of() : src.stream().map(RiskLevelVo::of).toList();
    }

    public static PageResult<RiskLevelVo> ofPage(PageResult<RiskLevelPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
