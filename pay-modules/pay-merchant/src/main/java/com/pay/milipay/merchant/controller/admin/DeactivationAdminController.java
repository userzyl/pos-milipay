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
import com.pay.milipay.merchant.service.DeactivationService;
import com.pay.milipay.merchant.service.DeactivationService.Declaration;
import com.pay.milipay.merchant.service.DeactivationService.Holder;
import com.pay.milipay.merchant.service.DeactivationService.InFlightItem;
import com.pay.milipay.merchant.service.DeactivationService.ItemView;
import com.pay.milipay.merchant.service.DeactivationService.OrderView;
import com.pay.milipay.merchant.service.DeactivationService.ReportDecision;
import com.pay.milipay.merchant.service.DeactivationService.Stage;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 主体停用作业链管理端（§5.5 / B-01 / AUD-18）。
 *
 * <p>三套入口：平台侧 {@code /v1/admin/mch/status}、服务商侧 {@code /v1/partner/merchants/status}
 * （只生成申请单，审批前不改状态）、直连 {@code /v1/admin/dm/status}。
 * 全部走作业单，<b>禁止直接改 status</b>。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class DeactivationAdminController {

    private final DeactivationService service;

    public DeactivationAdminController(DeactivationService service) {
        this.service = service;
    }

    public record OpenRequest(@JsonProperty("subject_type") String subjectType,
                              @JsonProperty("deactivate_type") String deactivateType,
                              @JsonProperty("tenant_id") String tenantId,
                              @JsonProperty("subject_no") String subjectNo,
                              @JsonProperty("reason_code") String reasonCode,
                              @JsonProperty("reason") String reason,
                              @JsonProperty("approval_no") String approvalNo) {
    }

    public record InFlightRequest(@JsonProperty("biz_type") String bizType,
                                  @JsonProperty("biz_no") String bizNo,
                                  @JsonProperty("amount_fen") Long amountFen,
                                  @JsonProperty("age_days") Integer ageDays,
                                  @JsonProperty("owner") String owner,
                                  @JsonProperty("status") String status) {
    }

    public record DeclarationRequest(@JsonProperty("biz_type") String bizType,
                                     @JsonProperty("biz_no") String bizNo,
                                     @JsonProperty("declared_status") String declaredStatus,
                                     @JsonProperty("channel_evidence") String channelEvidence,
                                     @JsonProperty("approver") String approver,
                                     @JsonProperty("reviewer") String reviewer) {
    }

    public record HolderRequest(@JsonProperty("refund_holder") String refundHolder,
                                @JsonProperty("recon_holder") String reconHolder,
                                @JsonProperty("settle_holder") String settleHolder,
                                @JsonProperty("profit_holder") String profitHolder) {
    }

    public record ReportRequest(@JsonProperty("source_no") String sourceNo,
                                @JsonProperty("decision") String decision,
                                @JsonProperty("deadline") LocalDateTime deadline,
                                @JsonProperty("channel_receipt_no") String channelReceiptNo,
                                @JsonProperty("approver") String approver,
                                @JsonProperty("approval_no") String approvalNo,
                                @JsonProperty("remark") String remark) {
    }

    public record AdvanceRequest(@JsonProperty("op_no") String opNo,
                                 @JsonProperty("to_stage") Integer toStage,
                                 @JsonProperty("inflight") List<InFlightRequest> inflight,
                                 @JsonProperty("declaration") DeclarationRequest declaration,
                                 @JsonProperty("holder") HolderRequest holder,
                                 @JsonProperty("reports") List<ReportRequest> reports) {
    }

    public record ApproveRequest(@JsonProperty("op_no") String opNo,
                                 @JsonProperty("approved") Boolean approved,
                                 @JsonProperty("remark") String remark) {
    }

    /**
     * 平台侧商户停用：只生成作业单，审批通过才改状态。
     *
     * <p>{@code deactivate_type} 允许 SUSPEND（停用）/ CLEAR（清退）/ CANCEL（注销）；
     * 注销走六道闸门，由 {@code advance} 逐阶段校验。</p>
     */
    @PostMapping("/v1/admin/mch/status")
    @RequirePermission(PermissionCodes.MERCHANT_PROFILE_STATUS)
    public Result<OrderView> adminMerchantStatus(@RequestBody OpenRequest request) {
        TokenClaims claims = requirePlatform();
        return Result.ok(open(request, DeactivationService.SubjectType.MCH, claims.accountId(),
                        "PLATFORM"), TraceContext.requestId(), TraceContext.traceId());
    }

    /** 服务商侧发起停用申请：只生成申请单，审批前主体状态不变（AUD-18 验收要点）。 */
    @PostMapping("/v1/partner/merchants/status")
    @RequirePermission(PermissionCodes.SP_MERCHANT_STATUS)
    public Result<OrderView> partnerMerchantStatus(@RequestBody OpenRequest request) {
        TokenClaims claims = requireServiceProvider();
        if (request == null || request.tenantId() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // F07 / R-6.13.1-08：服务商只能发起"停用"，不得发起清退/注销
        if (request.deactivateType() != null && !request.deactivateType().isBlank()
                && !"SUSPEND".equalsIgnoreCase(request.deactivateType().trim())) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "服务商只能发起停用，不能清退或注销");
        }
        // P0-21 归属校验在服务层（Controller 不得依赖 Repository）
        return Result.ok(service.openForServiceProvider(
                        toCommand(request, DeactivationService.SubjectType.MCH, claims.accountId(), "SELF"),
                        claims.tenantId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 直连商户停用：必须先前置关合单。 */
    @PostMapping("/v1/admin/dm/status")
    @RequirePermission(PermissionCodes.MERCHANT_DIRECT_STATUS)
    public Result<OrderView> adminDirectMerchantStatus(@RequestBody OpenRequest request) {
        TokenClaims claims = requirePlatform();
        return Result.ok(open(request, DeactivationService.SubjectType.DM, claims.accountId(),
                        "PLATFORM"), TraceContext.requestId(), TraceContext.traceId());
    }

    /** 服务商停用。 */
    @PostMapping("/v1/admin/sp/status")
    @RequirePermission(PermissionCodes.MERCHANT_SP_REVIEW)
    public Result<OrderView> adminServiceProviderStatus(@RequestBody OpenRequest request) {
        TokenClaims claims = requirePlatform();
        return Result.ok(open(request, DeactivationService.SubjectType.SP, claims.accountId(),
                        "PLATFORM"), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/deactivate/orders")
    @RequirePermission(PermissionCodes.MERCHANT_DEACTIVATE_LIST)
    public Result<List<OrderView>> list(@RequestParam(name = "tenant_id", required = false) String tenantId,
                                        @RequestParam(name = "subject_type", required = false) String subjectType,
                                        @RequestParam(name = "subject_no", required = false) String subjectNo,
                                        @RequestParam(name = "status", required = false) String status) {
        requirePlatform();
        return Result.ok(service.list(tenantId, subjectType, subjectNo, status),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/deactivate/orders/detail")
    @RequirePermission(PermissionCodes.MERCHANT_DEACTIVATE_DETAIL)
    public Result<OrderView> detail(@RequestParam("op_no") String opNo) {
        requirePlatform();
        return Result.ok(service.detail(opNo), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/deactivate/orders/items")
    @RequirePermission(PermissionCodes.MERCHANT_DEACTIVATE_ITEMS)
    public Result<List<ItemView>> items(@RequestParam("op_no") String opNo) {
        requirePlatform();
        return Result.ok(service.items(opNo), TraceContext.requestId(), TraceContext.traceId());
    }

    /** 推进阶段：六步逐级，缺前置直接拒绝。 */
    @PostMapping("/v1/admin/deactivate/orders/advance")
    @RequirePermission(PermissionCodes.MERCHANT_DEACTIVATE_ADVANCE)
    public Result<OrderView> advance(@RequestBody AdvanceRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.opNo() == null || request.toStage() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        Stage target;
        try {
            target = Stage.of(request.toStage());
        } catch (IllegalArgumentException e) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, e.getMessage());
        }
        return Result.ok(service.advance(new DeactivationService.AdvanceCommand(request.opNo(),
                        target, toInflight(request.inflight()), toDeclaration(request.declaration()),
                        toHolder(request.holder()), toReports(request.reports()),
                        claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 审批：通过才改状态，且审批人 ≠ 发起人。 */
    @PostMapping("/v1/admin/deactivate/orders/approve")
    @RequirePermission(PermissionCodes.MERCHANT_DEACTIVATE_APPROVE)
    public Result<OrderView> approve(@RequestBody ApproveRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.opNo() == null || request.approved() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.approve(request.opNo(), claims.accountId(),
                        request.approved(), request.remark()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private OrderView open(OpenRequest request, DeactivationService.SubjectType subjectType,
                           String submitter, String applicantRole) {
        return service.open(toCommand(request, subjectType, submitter, applicantRole));
    }

    private static DeactivationService.OpenCommand toCommand(OpenRequest request,
                                                             DeactivationService.SubjectType subjectType,
                                                             String submitter, String applicantRole) {
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        DeactivationService.DeactivateType type = parseType(request.deactivateType());
        return new DeactivationService.OpenCommand(subjectType, type,
                request.tenantId(), request.subjectNo(), request.reasonCode(), request.reason(),
                submitter, applicantRole, request.approvalNo());
    }

    private static DeactivationService.DeactivateType parseType(String type) {
        String value = type == null ? "SUSPEND" : type.trim().toUpperCase();
        try {
            return DeactivationService.DeactivateType.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "停用类型只能是 SUSPEND / CLEAR / CANCEL: " + type);
        }
    }

    private static List<InFlightItem> toInflight(List<InFlightRequest> list) {
        if (list == null) {
            return List.of();
        }
        return list.stream().map(item -> new InFlightItem(item.bizType(), item.bizNo(),
                item.amountFen() == null ? 0L : item.amountFen(),
                item.ageDays() == null ? 0 : item.ageDays(), item.owner(), item.status())).toList();
    }

    private static Declaration toDeclaration(DeclarationRequest request) {
        if (request == null) {
            return null;
        }
        return new Declaration(request.bizType(), request.bizNo(), request.declaredStatus(),
                request.channelEvidence(), request.approver(), request.reviewer());
    }

    private static Holder toHolder(HolderRequest request) {
        if (request == null) {
            return null;
        }
        return new Holder(request.refundHolder(), request.reconHolder(), request.settleHolder(),
                request.profitHolder());
    }

    private static List<ReportDecision> toReports(List<ReportRequest> list) {
        if (list == null) {
            return List.of();
        }
        return list.stream().map(item -> new ReportDecision(item.sourceNo(), item.decision(),
                item.deadline(), item.channelReceiptNo(), item.approver(), item.approvalNo(),
                item.remark())).toList();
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
