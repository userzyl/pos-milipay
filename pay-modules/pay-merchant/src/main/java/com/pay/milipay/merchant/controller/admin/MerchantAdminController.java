package com.pay.milipay.merchant.controller.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.merchant.controller.dto.*;
import com.pay.milipay.merchant.service.MerchantAdminService;
import com.pay.milipay.merchant.service.MerchantAdminService.ApplyView;
import com.pay.milipay.merchant.service.MerchantAdminService.DirectMchView;
import com.pay.milipay.merchant.service.MerchantAdminService.MchView;
import com.pay.milipay.merchant.service.MerchantAdminService.SpView;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商户管理接口（平台运营域）。管理端只允许平台域；商户端入口拆分到 MerchantApplyController。
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantAdminController {

    public record ReviewRequest(@JsonProperty("tenant_id") String tenantId,
                                @JsonProperty("no") String no,
                                @JsonProperty("status") String status) {
    }

    private final MerchantAdminService service;

    /** §6.11.1 平台代建（draft 语义）与通用字段；可选装配，缺失时旧建档路径仍可用。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.service.MerchantProfileOpsService profileOpsService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.service.GuaranteeService guaranteeService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.service.KycService kycService;

    public MerchantAdminController(MerchantAdminService service) {
        this.service = service;
    }

    public record GuaranteeActionRequest(@JsonProperty("tenant_id") String tenantId,
                                         @JsonProperty("sp_no") String spNo,
                                         @JsonProperty("amount_fen") Long amountFen,
                                         @JsonProperty("ref_no") String refNo,
                                         @JsonProperty("approval_no") String approvalNo) {
    }

    @GetMapping("/v1/admin/mch/list")
    @RequirePermission(PermissionCodes.MERCHANT_PROFILE_READ)
    public Result<List<MchView>> merchants(@RequestParam(name = "status", required = false) String status) {
        requirePlatform();
        return Result.ok(service.merchants(status), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/mch/page")
    @RequirePermission(PermissionCodes.MERCHANT_PROFILE_PAGE)
    public Result<PageResult<MchView>> merchantPage(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        requirePlatform();
        return Result.ok(service.merchantPage(status, keyword, page, pageSize),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/sp")
    @RequirePermission(PermissionCodes.SP_PROFILE_READ)
    public Result<PageResult<SpView>> serviceProviders(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        requirePlatform();
        return Result.ok(service.serviceProviders(status, keyword, page, pageSize),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/sp/detail")
    @RequirePermission(PermissionCodes.SP_PROFILE_DETAIL)
    public Result<SpView> serviceProvider(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam("sp_no") String spNo) {
        requirePlatform();
        return Result.ok(service.serviceProvider(tenantId, spNo),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/dm")
    @RequirePermission(PermissionCodes.MERCHANT_DIRECT_READ)
    public Result<PageResult<DirectMchView>> directMerchants(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        requirePlatform();
        return Result.ok(service.directMerchants(status, keyword, page, pageSize),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/dm/detail")
    @RequirePermission(PermissionCodes.MERCHANT_DIRECT_DETAIL)
    public Result<DirectMchView> directMerchant(@RequestParam("tenant_id") String tenantId,
                                                @RequestParam("mch_no") String mchNo) {
        requirePlatform();
        return Result.ok(service.directMerchant(tenantId, mchNo),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/mch/detail")
    @RequirePermission(PermissionCodes.MERCHANT_PROFILE_DETAIL)
    public Result<MchView> merchant(@RequestParam("tenant_id") String tenantId,
                                    @RequestParam("mch_no") String mchNo) {
        requirePlatform();
        return Result.ok(service.merchant(tenantId, mchNo), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/sp/review")
    @RequirePermission(PermissionCodes.SP_PROFILE_REVIEW)
    public Result<SpView> reviewServiceProvider(@RequestBody ReviewRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null || request.no() == null
                || request.status() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.reviewServiceProvider(request.tenantId(), request.no(),
                        request.status()), TraceContext.requestId(), TraceContext.traceId());
    }

    public record CreateMerchantRequest(@JsonProperty("tenant_id") String tenantId,
                                        @JsonProperty("mch_no") String mchNo,
                                        @JsonProperty("mch_name") String mchName,
                                        @JsonProperty("sp_no") String spNo,
                                        @JsonProperty("category_code") String categoryCode,
                                        @JsonProperty("channel_code") String channelCode,
                                        @JsonProperty("source_no") String sourceNo,
                                        // ---- §6.11.1 前端 MchCreatePayload ----
                                        @JsonProperty("license_no") String licenseNo,
                                        @JsonProperty("legal_name") String legalName,
                                        @JsonProperty("contact_name") String contactName,
                                        @JsonProperty("contact_mobile") String contactMobile,
                                        @JsonProperty("draft") Boolean draft,
                                        @JsonProperty("approval_no") String approvalNo) {
    }

    /** M-04：商户档案创建入口（不再经通用 CRUD 裸建）。 */
    @PostMapping("/v1/admin/mch/create")
    @RequirePermission(PermissionCodes.MERCHANT_PROFILE_CREATE)
    public Result<?> createMerchant(@RequestBody CreateMerchantRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // 新契约（前端 MchCreatePayload）：只建档不激活，状态 DRAFT；平台代建无审批单号拒绝。
        if (request.licenseNo() != null || request.draft() != null || request.approvalNo() != null) {
            if (profileOpsService == null) {
                throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                        "商户建档服务未装配");
            }
            return Result.ok(profileOpsService.createDraft(
                            new com.pay.milipay.merchant.service.MerchantProfileOpsService.DraftCommand(
                                    request.spNo(), request.mchName(), request.licenseNo(),
                                    request.legalName(), request.contactName(),
                                    request.contactMobile(), request.categoryCode(),
                                    request.approvalNo(), claims.accountId()),
                            Boolean.TRUE.equals(request.draft())),
                    TraceContext.requestId(), TraceContext.traceId());
        }
        MchView view = service.createMerchant(new MerchantAdminService.CreateMchCommand(
                request.tenantId(), request.mchNo(), request.mchName(), request.spNo(),
                null, request.categoryCode(), request.channelCode(),
                request.sourceNo()));
        return Result.ok(view, TraceContext.requestId(), TraceContext.traceId());
    }

    /** S04 / 裁决 20：存量商户租户脏数据只读报告（tenant_id <> mch_no）。 */
    @GetMapping("/v1/admin/mch/tenant-mismatch")
    @RequirePermission(PermissionCodes.MERCHANT_PROFILE_READMISMATCH)
    public Result<List<MchView>> tenantMismatch() {
        requirePlatform();
        return Result.ok(service.tenantMismatchReport(), TraceContext.requestId(),
                TraceContext.traceId());
    }

    @PostMapping("/v1/admin/mch/review")
    @RequirePermission(PermissionCodes.MERCHANT_PROFILE_REVIEW)
    public Result<MchView> reviewMerchant(@RequestBody ReviewRequest request) {        requirePlatform();
        if (request == null || request.tenantId() == null || request.no() == null
                || request.status() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.reviewMerchant(request.tenantId(), request.no(), request.status()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    public record KycOwnerRequest(@JsonProperty("name") String name,
                                  @JsonProperty("id_type") String idType,
                                  @JsonProperty("id_no") String idNo,
                                  @JsonProperty("nationality") String nationality,
                                  @JsonProperty("ownership_bp") Integer ownershipBp,
                                  @JsonProperty("controller") Boolean controller) {
    }

    public record KycSubmitRequest(@JsonProperty("tenant_id") String tenantId,
                                   @JsonProperty("mch_no") String mchNo,
                                   @JsonProperty("sp_no") String spNo,
                                   @JsonProperty("legal_name") String legalName,
                                   @JsonProperty("legal_id_type") String legalIdType,
                                   @JsonProperty("legal_id_no") String legalIdNo,
                                   @JsonProperty("contact_name") String contactName,
                                   @JsonProperty("contact_phone") String contactPhone,
                                   @JsonProperty("owners") java.util.List<KycOwnerRequest> owners) {
    }

    public record KycReviewRequest(@JsonProperty("tenant_id") String tenantId,
                                   @JsonProperty("mch_no") String mchNo,
                                   @JsonProperty("conclusion") String conclusion,
                                   @JsonProperty("reason") String reason) {
    }

    /** CHN-07：提交 KYC（含受益所有人与名单筛查）。 */
    @PostMapping("/v1/admin/kyc/submit")
    @RequirePermission(PermissionCodes.MERCHANT_KYC_SUBMIT)
    public Result<com.pay.milipay.merchant.service.KycService.KycView> kycSubmit(
            @RequestBody KycSubmitRequest request) {
        requirePlatform();
        requireKyc();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        java.util.List<com.pay.milipay.merchant.service.KycService.OwnerInput> owners =
                request.owners() == null ? java.util.List.of() : request.owners().stream()
                        .filter(java.util.Objects::nonNull)
                        .map(o -> new com.pay.milipay.merchant.service.KycService.OwnerInput(
                                o.name(), o.idType(), o.idNo(), o.nationality(),
                                o.ownershipBp(), o.controller()))
                        .toList();
        var view = kycService.submit(new com.pay.milipay.merchant.service.KycService.SubmitCommand(
                request.tenantId(), request.mchNo(), request.spNo(), request.legalName(),
                request.legalIdType(), request.legalIdNo(), request.contactName(),
                request.contactPhone(), owners, SecurityContext.claims().accountId()));
        return Result.ok(view, TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/kyc/approve")
    @RequirePermission(PermissionCodes.MERCHANT_KYC_APPROVE)
    public Result<com.pay.milipay.merchant.service.KycService.KycView> kycApprove(
            @RequestBody KycReviewRequest request) {
        requirePlatform();
        requireKyc();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(kycService.approve(request.tenantId(), request.mchNo(),
                        SecurityContext.claims().accountId(), request.conclusion()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/kyc/reject")
    @RequirePermission(PermissionCodes.MERCHANT_KYC_REJECT)
    public Result<com.pay.milipay.merchant.service.KycService.KycView> kycReject(
            @RequestBody KycReviewRequest request) {
        requirePlatform();
        requireKyc();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(kycService.reject(request.tenantId(), request.mchNo(),
                        request.reason(), SecurityContext.claims().accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/kyc/detail")
    @RequirePermission(PermissionCodes.MERCHANT_KYC_READ)
    public Result<com.pay.milipay.merchant.service.KycService.KycView> kycDetail(
            @RequestParam("tenant_id") String tenantId, @RequestParam("mch_no") String mchNo) {
        requirePlatform();
        requireKyc();
        return Result.ok(kycService.detail(tenantId, mchNo),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private void requireKyc() {
        if (kycService == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "KYC 服务不可用");
        }
    }

    @GetMapping("/v1/admin/mch/guarantee")
    @RequirePermission(PermissionCodes.FINANCE_GUARANTEE_READ)
    public Result<com.pay.milipay.merchant.service.GuaranteeService.GuaranteeView> guaranteeView(
            @RequestParam("tenant_id") String tenantId, @RequestParam("sp_no") String spNo) {
        requirePlatform();
        requireGuarantee();
        return Result.ok(guaranteeService.view(tenantId, spNo), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/mch/guarantee/pay")
    @RequirePermission(PermissionCodes.FINANCE_GUARANTEE_PAY)
    public Result<GuaranteeFlowVo> guaranteePay(
            @RequestBody GuaranteeActionRequest request) {
        return guaranteeAction(request, "PAY");
    }

    @PostMapping("/v1/admin/mch/guarantee/freeze")
    @RequirePermission(PermissionCodes.FINANCE_GUARANTEE_FREEZE)
    public Result<GuaranteeFlowVo> guaranteeFreeze(
            @RequestBody GuaranteeActionRequest request) {
        return guaranteeAction(request, "FREEZE");
    }

    @PostMapping("/v1/admin/mch/guarantee/deduct")
    @RequirePermission(PermissionCodes.FINANCE_GUARANTEE_DEDUCT)
    public Result<GuaranteeFlowVo> guaranteeDeduct(
            @RequestBody GuaranteeActionRequest request) {
        return guaranteeAction(request, "DEDUCT");
    }

    @PostMapping("/v1/admin/mch/guarantee/refund")
    @RequirePermission(PermissionCodes.FINANCE_GUARANTEE_REFUND)
    public Result<GuaranteeFlowVo> guaranteeRefund(
            @RequestBody GuaranteeActionRequest request) {
        return guaranteeAction(request, "REFUND");
    }

    private Result<GuaranteeFlowVo> guaranteeAction(
            GuaranteeActionRequest request, String action) {
        requirePlatform();
        requireGuarantee();
        if (request == null || request.tenantId() == null || request.spNo() == null
                || request.amountFen() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String operator = SecurityContext.claims().accountId();
        long amount = request.amountFen();
        var flow = switch (action) {
            case "PAY" -> guaranteeService.pay(request.tenantId(), request.spNo(), amount,
                    request.refNo(), operator);
            case "FREEZE" -> guaranteeService.freeze(request.tenantId(), request.spNo(), amount,
                    request.refNo(), operator);
            case "DEDUCT" -> guaranteeService.deduct(request.tenantId(), request.spNo(), amount,
                    request.refNo(), request.approvalNo(), operator);
            default -> guaranteeService.refund(request.tenantId(), request.spNo(), amount,
                    request.refNo(), request.approvalNo(), operator);
        };
        return Result.ok(GuaranteeFlowVo.of(flow), TraceContext.requestId(), TraceContext.traceId());
    }

    private void requireGuarantee() {
        if (guaranteeService == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "保证金服务不可用");
        }
    }

    @GetMapping("/v1/admin/mch/applyments")
    @RequirePermission(PermissionCodes.MERCHANT_APPLYMENT_READ)
    public Result<List<ApplyView>> applyments(@RequestParam("tenant_id") String tenantId,
                                              @RequestParam(name = "mch_no", required = false) String mchNo) {
        requirePlatform();
        return Result.ok(service.applyments(tenantId, mchNo), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/mch/apply/advance")
    @RequirePermission(PermissionCodes.MERCHANT_APPLY_REVIEW)
    public Result<ApplyView> advance(@RequestBody StepRequest request) {
        requirePlatform();
        if (request == null || request.applyNo() == null || request.targetStep() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.advance(request.applyNo(), request.targetStep()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    // ---- S04：资质台账（§6.12 最小闭环：登记/换证 + 商户详情展示） ----

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.service.MerchantQualificationService qualificationService;

    public record QualificationCreateRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("mch_no") String mchNo,
            @JsonProperty("sp_no") String spNo,
            @JsonProperty("qual_type") String qualType,
            @JsonProperty("cert_name") String certName,
            @JsonProperty("cert_no") String certNo,
            @JsonProperty("effective_from") java.time.LocalDateTime effectiveFrom,
            @JsonProperty("expire_at") java.time.LocalDateTime expireAt,
            @JsonProperty("issuer") String issuer,
            @JsonProperty("media_ref") String mediaRef,
            @JsonProperty("channel_codes") String channelCodes,
            @JsonProperty("remark") String remark) {
    }

    /** 资质登记/换证（换证 = 同类型版本递增，旧版本 RETIRED 保留）。 */
    @PostMapping("/v1/admin/mch/qualifications")
    @RequirePermission(PermissionCodes.MERCHANT_QUALIFICATION_WRITE)
    public Result<com.pay.milipay.merchant.service.MerchantQualificationService.QualificationView>
    createQualification(@RequestBody QualificationCreateRequest request) {
        requirePlatform();
        if (qualificationService == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "资质台账服务不可用");
        }
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        var view = qualificationService.create(
                new com.pay.milipay.merchant.service.MerchantQualificationService.CreateCommand(
                        request.tenantId(), request.mchNo(), request.spNo(), request.qualType(),
                        request.certName(), request.certNo(), request.effectiveFrom(),
                        request.expireAt(), request.issuer(), request.mediaRef(),
                        request.channelCodes(), request.remark(),
                        SecurityContext.claims() == null ? null
                                : SecurityContext.claims().accountId()));
        return Result.ok(view, TraceContext.requestId(), TraceContext.traceId());
    }

    /** 商户资质清单（商户详情"资质"页签，§6.11.2）。 */
    @GetMapping("/v1/admin/mch/qualifications")
    @RequirePermission(PermissionCodes.MERCHANT_QUALIFICATION_READ)
    public Result<List<com.pay.milipay.merchant.service.MerchantQualificationService.QualificationView>>
    qualifications(@RequestParam("tenant_id") String tenantId,
                   @RequestParam("mch_no") String mchNo) {
        requirePlatform();
        if (qualificationService == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "资质台账服务不可用");
        }
        return Result.ok(qualificationService.list(tenantId, mchNo),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 39 号清单遗留（§6.12 ③）：到期统计——days 天内将到期商户数 + 清单（权限复用资质读码）。 */
    @GetMapping("/v1/admin/mch/qualification-expiring")
    @RequirePermission(PermissionCodes.MERCHANT_QUALIFICATION_EXPIRING)
    public Result<com.pay.milipay.merchant.service.MerchantQualificationService.ExpiringView>
    qualificationExpiring(@RequestParam(name = "days", defaultValue = "30") int days) {
        requirePlatform();
        if (qualificationService == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "资质台账服务不可用");
        }
        return Result.ok(qualificationService.expiring(days, java.time.LocalDateTime.now()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    // ---- S04 / W18：进件资料补录（证件/联系人/门店/银行组数据源列） ----

    public record ApplymentProfileRequest(
            @JsonProperty("apply_no") String applyNo,
            @JsonProperty("organization_type") String organizationType,
            @JsonProperty("id_doc_type") String idDocType,
            @JsonProperty("id_doc_number") String idDocNumber,
            @JsonProperty("id_doc_valid_from") java.time.LocalDateTime idDocValidFrom,
            @JsonProperty("id_doc_valid_to") java.time.LocalDateTime idDocValidTo,
            @JsonProperty("id_doc_media") String idDocMedia,
            @JsonProperty("contact_name") String contactName,
            @JsonProperty("contact_phone") String contactPhone,
            @JsonProperty("contact_email") String contactEmail,
            @JsonProperty("store_name") String storeName,
            @JsonProperty("store_address") String storeAddress,
            @JsonProperty("store_media") String storeMedia,
            @JsonProperty("service_phone") String servicePhone,
            @JsonProperty("bank_address_code") String bankAddressCode,
            @JsonProperty("bank_branch_id") String bankBranchId,
            @JsonProperty("bank_account_type") String bankAccountType) {
    }

    @PostMapping("/v1/admin/mch/applyment/profile")
    @RequirePermission(PermissionCodes.MERCHANT_APPLYMENT_PROFILE)
    public Result<ApplyView> fillApplymentProfile(@RequestBody ApplymentProfileRequest request) {
        requirePlatform();
        if (request == null || request.applyNo() == null || request.applyNo().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        var view = service.fillApplymentProfile(request.applyNo(),
                new MerchantAdminService.ApplymentProfileInput(
                        request.organizationType(), request.idDocType(), request.idDocNumber(),
                        request.idDocValidFrom(), request.idDocValidTo(), request.idDocMedia(),
                        request.contactName(), request.contactPhone(), request.contactEmail(),
                        request.storeName(), request.storeAddress(), request.storeMedia(),
                        request.servicePhone(), request.bankAddressCode(), request.bankBranchId(),
                        request.bankAccountType()),
                SecurityContext.claims() == null ? null : SecurityContext.claims().accountId());
        return Result.ok(view, TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
