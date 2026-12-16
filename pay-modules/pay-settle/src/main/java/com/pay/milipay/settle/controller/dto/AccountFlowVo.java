package com.pay.milipay.settle.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.settle.repository.model.AccountFlowPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.time.LocalDateTime;

/** AccountFlowPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 AccountFlowPO。 */
@Schema(name = "AccountFlowPO")
public class AccountFlowVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String flowNo;
    public String accountNo;
    public String tenantId;
    public String bizType;
    public String direction;
    public Long amount;
    public Long availableBefore;
    public Long availableAfter;
    public Long frozenBefore;
    public Long frozenAfter;
    public Long inTransitBefore;
    public Long inTransitAfter;
    public String refNo;
    public String reasonCode;
    public String operator;
    public String reviewer;
    public String dictVersion;
    public String ruleVersion;
    public LocalDateTime occurredAt;

    public static AccountFlowVo of(AccountFlowPO src) {
        if (src == null) {
            return null;
        }
        AccountFlowVo v = new AccountFlowVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.flowNo = src.flowNo;
        v.accountNo = src.accountNo;
        v.tenantId = src.tenantId;
        v.bizType = src.bizType;
        v.direction = src.direction;
        v.amount = src.amount;
        v.availableBefore = src.availableBefore;
        v.availableAfter = src.availableAfter;
        v.frozenBefore = src.frozenBefore;
        v.frozenAfter = src.frozenAfter;
        v.inTransitBefore = src.inTransitBefore;
        v.inTransitAfter = src.inTransitAfter;
        v.refNo = src.refNo;
        v.reasonCode = src.reasonCode;
        v.operator = src.operator;
        v.reviewer = src.reviewer;
        v.dictVersion = src.dictVersion;
        v.ruleVersion = src.ruleVersion;
        v.occurredAt = src.occurredAt;
        return v;
    }

    public static List<AccountFlowVo> ofList(List<AccountFlowPO> src) {
        return src == null ? List.of() : src.stream().map(AccountFlowVo::of).toList();
    }

    public static PageResult<AccountFlowVo> ofPage(PageResult<AccountFlowPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
