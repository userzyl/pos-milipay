package com.pay.milipay.risk.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.risk.repository.model.RiskRulePO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** RiskRulePO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 RiskRulePO。 */
@Schema(name = "RiskRulePO")
public class RiskRuleVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String ruleNo;
    public String ruleVersion;
    public String ruleType;
    public String dimension;
    public String conditionJson;
    public String action;
    public Integer priority;
    public java.time.LocalDateTime effectiveFrom;
    public String status;

    public static RiskRuleVo of(RiskRulePO src) {
        if (src == null) {
            return null;
        }
        RiskRuleVo v = new RiskRuleVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.ruleNo = src.ruleNo;
        v.ruleVersion = src.ruleVersion;
        v.ruleType = src.ruleType;
        v.dimension = src.dimension;
        v.conditionJson = src.conditionJson;
        v.action = src.action;
        v.priority = src.priority;
        v.effectiveFrom = src.effectiveFrom;
        v.status = src.status;
        return v;
    }

    public static List<RiskRuleVo> ofList(List<RiskRulePO> src) {
        return src == null ? List.of() : src.stream().map(RiskRuleVo::of).toList();
    }

    public static PageResult<RiskRuleVo> ofPage(PageResult<RiskRulePO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
