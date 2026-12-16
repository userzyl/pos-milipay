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
import com.pay.milipay.merchant.service.MerchantQualificationService;
import com.pay.milipay.merchant.service.MerchantQualificationService.CategoryGateView;
import com.pay.milipay.merchant.service.MerchantQualificationService.QualificationDetail;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商户资质台账管理端（§6.12，P-OP-25）。
 *
 * <p>独立于 KYC 路径：KYC 回答"这个主体真不真"，资质回答"这些证还有效吗"。
 * 两条语义混用会把"材料齐全的壳公司"和"证照过期的正常商户"都判错。</p>
 *
 * <p>状态流转：PENDING → APPROVED / REJECTED（驳回原因必填）；换证生成新版本，
 * 旧版本 RETIRED 保留。过期只限制新增交易，退款/查询/对账/结算不受影响。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class QualificationAdminController {

    private final MerchantQualificationService qualificationService;

    public QualificationAdminController(MerchantQualificationService qualificationService) {
        this.qualificationService = qualificationService;
    }

    public record SubmitRequest(@JsonProperty("tenant_id") String tenantId,
                                @JsonProperty("mch_no") String mchNo,
                                @JsonProperty("qual_type") String qualType,
                                @JsonProperty("cert_no") String certNo,
                                @JsonProperty("issuer") String issuer,
                                @JsonProperty("valid_from") LocalDateTime validFrom,
                                @JsonProperty("valid_to") LocalDateTime validTo,
                                @JsonProperty("qual_name") String qualName,
                                @JsonProperty("media_ref") String mediaRef,
                                @JsonProperty("annual_check") String annualCheck) {
    }

    public record ReviewRequest(@JsonProperty("qual_no") String qualNo,
                                @JsonProperty("reason") String reason) {
    }

    @GetMapping("/v1/admin/qualifications/list")
    @RequirePermission(PermissionCodes.MERCHANT_QUALIFICATION_READ)
    public Result<List<QualificationDetail>> list(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "keyword", required = false) String keyword) {
        requirePlatform();
        return Result.ok(qualificationService.listAll(status, keyword),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/qualifications/submit")
    @RequirePermission(PermissionCodes.MERCHANT_QUALIFICATION_WRITE)
    public Result<QualificationDetail> submit(@RequestBody SubmitRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String tenantId = qualificationService.resolveTenant(request.tenantId(), request.mchNo());
        return Result.ok(qualificationService.submit(
                        new MerchantQualificationService.SubmitCommand(tenantId, request.mchNo(),
                                request.qualType(), request.certNo(), request.issuer(),
                                request.validFrom(), request.validTo(), request.qualName(),
                                request.mediaRef(), request.annualCheck(), claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/qualifications/approve")
    @RequirePermission(PermissionCodes.MERCHANT_QUALIFICATION_WRITE)
    public Result<QualificationDetail> approve(@RequestBody ReviewRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.qualNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(qualificationService.approve(request.qualNo(), claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/qualifications/reject")
    @RequirePermission(PermissionCodes.MERCHANT_QUALIFICATION_WRITE)
    public Result<QualificationDetail> reject(@RequestBody ReviewRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.qualNo() == null || request.reason() == null
                || request.reason().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "qual_no 与驳回原因必填");
        }
        return Result.ok(qualificationService.reject(request.qualNo(), request.reason(),
                        claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 类目 ↔ 必备资质联动闸门：缺件/过期类目返回 openable=false（服务端闸门，前端不可跳过）。 */
    @GetMapping("/v1/admin/qualifications/category-gates")
    @RequirePermission(PermissionCodes.MERCHANT_QUALIFICATION_READ)
    public Result<List<CategoryGateView>> categoryGates(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam("mch_no") String mchNo) {
        requirePlatform();
        return Result.ok(qualificationService.categoryGates(
                        qualificationService.resolveTenant(tenantId, mchNo), mchNo),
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
