package com.pay.milipay.merchant.controller.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.merchant.service.MerchantStatusApplyService;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 停用 / 恢复申请（§6.11.3 批量停用预览 + §6.13.2 服务商停用申请）。
 *
 * <p>服务商只能"发起申请"，执行由平台审批后完成；申请单在审批中时商户状态不变。
 * 批量停用只允许批量预览 + 逐笔确认，不存在"一键全停"。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantStatusApplyController {

    private final MerchantStatusApplyService applyService;

    public MerchantStatusApplyController(MerchantStatusApplyService applyService) {
        this.applyService = applyService;
    }

    public record PreviewRequest(@JsonProperty("mch_nos") List<String> mchNos,
                                 @JsonProperty("tenant_id") String tenantId,
                                 @JsonProperty("mch_no") String mchNo) {
    }

    public record ApplyRequest(@JsonProperty("tenant_id") String tenantId,
                               @JsonProperty("mch_no") String mchNo,
                               @JsonProperty("apply_type") String applyType,
                               @JsonProperty("reason_code") String reasonCode,
                               @JsonProperty("reason") String reason,
                               @JsonProperty("attachments") String attachments,
                               @JsonProperty("planned_effective_at") LocalDateTime plannedEffectiveAt,
                               @JsonProperty("notify_method") String notifyMethod,
                               @JsonProperty("impact_confirmed") Boolean impactConfirmed,
                               @JsonProperty("inflight_confirmed") Boolean inFlightConfirmed,
                               @JsonProperty("approval_no") String approvalNo) {
    }

    public record WithdrawRequest(@JsonProperty("op_no") String opNo,
                                  @JsonProperty("reason") String reason) {
    }

    public record RestoreReviewRequest(@JsonProperty("op_no") String opNo,
                                       @JsonProperty("approved") Boolean approved,
                                       @JsonProperty("remark") String remark) {
    }

    /** 平台侧批量停用预览：先看影响面，再逐笔确认（§6.11.3）。 */
    @PostMapping("/v1/admin/mch/deactivate-preview")
    @RequirePermission(PermissionCodes.MERCHANT_DEACTIVATE_LIST)
    public Result<List<MerchantStatusApplyService.PreviewRow>> adminPreview(
            @RequestBody PreviewRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if (request.mchNos() != null && !request.mchNos().isEmpty()) {
            return Result.ok(applyService.previewBatch(request.mchNos(), request.tenantId(), null),
                    TraceContext.requestId(), TraceContext.traceId());
        }
        if (request.mchNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "mch_no 或 mch_nos 必填");
        }
        return Result.ok(List.of(applyService.preview(request.tenantId(), request.mchNo())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 服务商侧批量停用预览：只返回自己名下商户影响面。 */
    @PostMapping("/v1/partner/merchants/deactivate-preview")
    @RequirePermission(PermissionCodes.SP_MERCHANT_STATUS)
    public Result<List<MerchantStatusApplyService.PreviewRow>> partnerPreview(
            @RequestBody PreviewRequest request) {
        TokenClaims claims = requireServiceProvider();
        if (request == null || request.mchNos() == null || request.mchNos().isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "mch_nos 必填");
        }
        return Result.ok(applyService.previewBatch(request.mchNos(), claims.tenantId(),
                        claims.tenantId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 服务商停用申请（唯一合法停用路径）：只建申请单，不执行停用。 */
    @PostMapping("/v1/partner/merchants/deactivate-apply")
    @RequirePermission(PermissionCodes.SP_MERCHANT_STATUS)
    public Result<MerchantStatusApplyService.ApplyResult> partnerApply(
            @RequestBody ApplyRequest request) {
        TokenClaims claims = requireServiceProvider();
        return Result.ok(applyService.apply(toCommand(request, claims.tenantId(), claims.accountId(),
                        "SELF")),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 平台代发起停用/恢复申请。 */
    @PostMapping("/v1/admin/mch/deactivate-apply")
    @RequirePermission(PermissionCodes.MERCHANT_PROFILE_STATUS)
    public Result<MerchantStatusApplyService.ApplyResult> adminApply(
            @RequestBody ApplyRequest request) {
        TokenClaims claims = requirePlatform();
        return Result.ok(applyService.apply(toCommand(request, request == null ? null
                        : request.tenantId(), claims.accountId(), "PLATFORM")),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 审批通过前可撤回；通过后只能走恢复申请（§6.13.2）。 */
    @PostMapping("/v1/partner/merchants/deactivate-withdraw")
    @RequirePermission(PermissionCodes.SP_MERCHANT_STATUS)
    public Result<MerchantStatusApplyService.ApplyResult> partnerWithdraw(
            @RequestBody WithdrawRequest request) {
        TokenClaims claims = requireServiceProvider();
        if (request == null || request.opNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "op_no 必填");
        }
        return Result.ok(applyService.withdraw(request.opNo(), request.reason(),
                        claims.accountId(), claims.tenantId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 恢复申请：商户已停用时由服务商发起，平台复核后恢复。 */
    @PostMapping("/v1/partner/merchants/restore-apply")
    @RequirePermission(PermissionCodes.SP_MERCHANT_STATUS)
    public Result<MerchantStatusApplyService.ApplyResult> partnerRestoreApply(
            @RequestBody ApplyRequest request) {
        TokenClaims claims = requireServiceProvider();
        return Result.ok(applyService.apply(toCommand(request, claims.tenantId(),
                        claims.accountId(), "SELF")),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 平台复核恢复申请。 */
    @PostMapping("/v1/admin/mch/restore/approve")
    @RequirePermission(PermissionCodes.MERCHANT_PROFILE_STATUS)
    public Result<MerchantStatusApplyService.ApplyResult> adminRestoreReview(
            @RequestBody RestoreReviewRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.opNo() == null || request.approved() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(applyService.approveRestore(request.opNo(), request.approved(),
                        request.remark(), claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private MerchantStatusApplyService.ApplyCommand toCommand(ApplyRequest request,
                                                              String tenantId, String submitter,
                                                              String role) {
        if (request == null || request.mchNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "mch_no 必填");
        }
        return new MerchantStatusApplyService.ApplyCommand(tenantId, request.mchNo(),
                request.applyType() == null ? "SUSPEND" : request.applyType(),
                request.reasonCode(), request.reason(), request.attachments(),
                request.plannedEffectiveAt(), request.notifyMethod(),
                Boolean.TRUE.equals(request.impactConfirmed()),
                Boolean.TRUE.equals(request.inFlightConfirmed()), submitter, role,
                request.approvalNo());
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }

    private TokenClaims requireServiceProvider() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.SERVICE_PROVIDER) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
