package com.pay.milipay.merchant.controller.partner;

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
import com.pay.milipay.merchant.controller.partner.dto.PartnerMerchantChangeRequest;
import com.pay.milipay.merchant.controller.partner.dto.PartnerMerchantReviewRequest;
import com.pay.milipay.merchant.controller.partner.dto.PartnerPromoterCreateRequest;
import com.pay.milipay.merchant.controller.partner.dto.PartnerPromoterStatusRequest;
import com.pay.milipay.merchant.service.MerchantAdminService;
import com.pay.milipay.merchant.service.MerchantAdminService.AgentCreateCommand;
import com.pay.milipay.merchant.service.MerchantAdminService.AgentView;
import com.pay.milipay.merchant.service.MerchantAdminService.ApplyCommand;
import com.pay.milipay.merchant.service.MerchantAdminService.ApplyView;
import com.pay.milipay.merchant.service.MerchantAdminService.MchChangeView;
import com.pay.milipay.merchant.service.MerchantAdminService.MchView;
import com.pay.milipay.merchant.service.MerchantAdminService.ProfileSubmitView;
import com.pay.milipay.merchant.service.MerchantAdminService.PromoterRelationView;
import com.pay.milipay.merchant.service.MerchantAdminService.PromoterView;
import com.pay.milipay.merchant.service.MerchantAdminService.SpProfileUpdate;
import com.pay.milipay.merchant.service.MerchantAdminService.SpView;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 服务商端商户/档案/代理（P-SP-02/05/10）：归属只取令牌，禁止跨服务商。 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class PartnerMerchantController {

    public record AgentStatusRequest(String relationNo, String status) {
    }

    private final MerchantAdminService service;

    public PartnerMerchantController(MerchantAdminService service) {
        this.service = service;
    }

    @GetMapping("/v1/partner/merchants")
    @RequirePermission(PermissionCodes.SP_MERCHANT_READ)
    public Result<PageResult<MchView>> merchants(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        TokenClaims claims = requirePartner();
        return Result.ok(service.partnerMerchants(claims.tenantId(), claims.spNo(), status,
                keyword, page, pageSize), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/partner/merchants/detail")
    @RequirePermission(PermissionCodes.SP_MERCHANT_DETAIL)
    public Result<MchView> merchant(@RequestParam("mch_no") String mchNo) {
        TokenClaims claims = requirePartner();
        return Result.ok(service.partnerMerchant(claims.tenantId(), claims.spNo(), mchNo),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/partner/merchants/apply")
    @RequirePermission(PermissionCodes.SP_MERCHANT_APPLY)
    public Result<ApplyView> apply(@RequestBody ApplyCommand command) {
        TokenClaims claims = requirePartner();
        return Result.ok(service.partnerApply(claims.tenantId(), claims.spNo(), command),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** P-SP-02 审核：只审核本服务商名下进件，审批结论与原因写回进件单。 */
    @PostMapping("/v1/partner/merchants/review")
    @RequirePermission(PermissionCodes.SP_MERCHANT_REVIEW)
    public Result<ApplyView> review(@RequestBody PartnerMerchantReviewRequest request) {
        TokenClaims claims = requirePartner();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.partnerReviewApplyment(claims.tenantId(), claims.spNo(),
                        claims.accountId(), request.applyNo(), request.decision(), request.reason()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** P-SP-02 变更：只为本服务商名下商户创建变更单，不直接改档案。 */
    @PostMapping("/v1/partner/merchants/change")
    @RequirePermission(PermissionCodes.SP_MERCHANT_CHANGE)
    public Result<MchChangeView> change(@RequestBody PartnerMerchantChangeRequest request) {
        TokenClaims claims = requirePartner();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.partnerChangeMerchant(claims.tenantId(), claims.spNo(),
                        claims.accountId(), request.mchNo(), request.changeType(),
                        request.materialDocRef(), request.rateVersionNo()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/partner/profile")
    @RequirePermission(PermissionCodes.SP_PROFILE_SELF_READ)
    public Result<SpView> profile() {
        TokenClaims claims = requirePartner();
        return Result.ok(service.partnerProfile(claims.tenantId(), claims.spNo()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/partner/profile")
    @RequirePermission(PermissionCodes.SP_PROFILE_UPDATE)
    public Result<SpView> updateProfile(@RequestBody SpProfileUpdate update) {
        TokenClaims claims = requirePartner();
        return Result.ok(service.partnerUpdateProfile(claims.tenantId(), claims.spNo(), update),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** P-SP-10 提交审核：写 outbox 事件，不直接改服务商状态。 */
    @PostMapping("/v1/partner/profile/submit")
    @RequirePermission(PermissionCodes.SP_PROFILE_SUBMIT)
    public Result<ProfileSubmitView> submitProfile() {
        TokenClaims claims = requirePartner();
        return Result.ok(service.partnerSubmitProfile(claims.tenantId(), claims.spNo()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/partner/agents")
    @RequirePermission(PermissionCodes.SP_AGENT_READ)
    public Result<PageResult<AgentView>> agents(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        TokenClaims claims = requirePartner();
        return Result.ok(service.partnerAgents(claims.tenantId(), claims.spNo(), page, pageSize),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/partner/agents")
    @RequirePermission(PermissionCodes.SP_AGENT_CREATE)
    public Result<AgentView> createAgent(@RequestBody AgentCreateCommand command) {
        TokenClaims claims = requirePartner();
        return Result.ok(service.partnerCreateAgent(claims.tenantId(), claims.spNo(), command),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/partner/agents/status")
    @RequirePermission(PermissionCodes.SP_AGENT_STATUS)
    public Result<AgentView> agentStatus(@RequestBody AgentStatusRequest request) {
        TokenClaims claims = requirePartner();
        if (request == null || request.relationNo() == null || request.status() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.partnerAgentStatus(claims.tenantId(), claims.spNo(),
                        request.relationNo(), request.status()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** P-SP-05 推广员列表：含邀请码与有效归属商户数（业绩基数）。 */
    @GetMapping("/v1/partner/promoters")
    @RequirePermission(PermissionCodes.SP_PROMOTER_READ)
    public Result<PageResult<PromoterView>> promoters(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        TokenClaims claims = requirePartner();
        return Result.ok(service.partnerPromoters(claims.tenantId(), claims.spNo(), page, pageSize),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** P-SP-05 新增推广员：邀请码由服务端生成，租户内唯一。 */
    @PostMapping("/v1/partner/promoters")
    @RequirePermission(PermissionCodes.SP_PROMOTER_CREATE)
    public Result<PromoterView> createPromoter(@RequestBody PartnerPromoterCreateRequest request) {
        TokenClaims claims = requirePartner();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.partnerCreatePromoter(claims.tenantId(), claims.spNo(),
                        request.name()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** P-SP-05 推广员启停。 */
    @PostMapping("/v1/partner/promoters/status")
    @RequirePermission(PermissionCodes.SP_PROMOTER_STATUS)
    public Result<PromoterView> promoterStatus(@RequestBody PartnerPromoterStatusRequest request) {
        TokenClaims claims = requirePartner();
        if (request == null || request.promoterNo() == null || request.status() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.partnerPromoterStatus(claims.tenantId(), claims.spNo(),
                        request.promoterNo(), request.status()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** P-SP-05 推广员-商户归属关系：只返回本服务商名下推广员的绑定。 */
    @GetMapping("/v1/partner/promoters/relations")
    @RequirePermission(PermissionCodes.SP_PROMOTER_RELATION_READ)
    public Result<PageResult<PromoterRelationView>> promoterRelations(
            @RequestParam(name = "promoter_no", required = false) String promoterNo,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        TokenClaims claims = requirePartner();
        return Result.ok(service.partnerPromoterRelations(claims.tenantId(), claims.spNo(),
                        promoterNo, page, pageSize),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePartner() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.SERVICE_PROVIDER
                || claims.spNo() == null || claims.spNo().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
