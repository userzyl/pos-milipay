package com.pay.milipay.govern.controller.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.govern.controller.dto.ApprovalOrderVo;
import com.pay.milipay.govern.service.ApprovalService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 审批中心补齐（S09 / §15.1）：创建审批单端点。
 *
 * <p>创建 APPROVAL 单（状态 DRAFT）：refType/refNo/标题/内容/节点角色；
 * 提交与节点决策复用既有 {@code /v1/admin/govern/approvals/*}。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ApprovalAdminController {

    public record ApprovalCreateRequest(
            @JsonProperty("ref_type") String refType,
            @JsonProperty("ref_no") String refNo,
            @JsonProperty("title") String title,
            @JsonProperty("content") String content,
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("amount") Long amount,
            @JsonProperty("role_codes") List<String> roleCodes) {
    }

    private final ApprovalService approvalService;

    public ApprovalAdminController(ApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @PostMapping("/v1/admin/approvals")
    @RequirePermission(PermissionCodes.GOV_APPROVAL_CREATE)
    public Result<ApprovalOrderVo> create(@RequestBody ApprovalCreateRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.refType() == null || request.refNo() == null
                || request.roleCodes() == null || request.roleCodes().isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "ref_type/ref_no/role_codes 必填");
        }
        ApprovalService.CreateCommand command = new ApprovalService.CreateCommand(
                request.refType(), request.refNo(), request.tenantId(), request.amount(),
                claims.accountId(), request.roleCodes(), request.title(), request.content());
        return Result.ok(ApprovalOrderVo.of(approvalService.create(command)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
