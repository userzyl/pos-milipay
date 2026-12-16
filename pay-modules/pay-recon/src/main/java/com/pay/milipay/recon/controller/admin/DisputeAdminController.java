package com.pay.milipay.recon.controller.admin;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.recon.controller.dto.DisputeAdjudicateRequest;
import com.pay.milipay.recon.controller.dto.DisputeCreateRequest;
import com.pay.milipay.recon.controller.dto.DisputeEvidenceRequest;
import com.pay.milipay.recon.controller.dto.DisputeFreezeRequest;
import com.pay.milipay.recon.repository.model.ReconDisputeCasePO;
import com.pay.milipay.recon.service.DisputeService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** S08 / §9.8：争议与拒付管理端点（先冻、后证、再定）。 */
@RestController
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class DisputeAdminController {

    private final DisputeService disputeService;

    public DisputeAdminController(DisputeService disputeService) {
        this.disputeService = disputeService;
    }

    @PostMapping("/v1/admin/dispute/cases")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.DISPUTE_CASE_WRITE)
    public Result<com.pay.milipay.recon.controller.dto.DisputeCaseVo> create(@RequestBody DisputeCreateRequest request) {
        requirePlatform();
        TokenClaims claims = SecurityContext.claims();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(com.pay.milipay.recon.controller.dto.DisputeCaseVo.of(disputeService.create(new DisputeService.CreateCommand(request.tenantId(),
                request.caseType(), request.payNo(), request.sourceRef(), claims.accountId()))));
    }

    @PostMapping("/v1/admin/dispute/case/freeze")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.DISPUTE_CASE_FREEZE)
    public Result<com.pay.milipay.recon.controller.dto.DisputeCaseVo> freeze(@RequestBody DisputeFreezeRequest request) {
        requirePlatform();
        TokenClaims claims = SecurityContext.claims();
        if (request == null || request.amountFen() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(com.pay.milipay.recon.controller.dto.DisputeCaseVo.of(disputeService.freeze(new DisputeService.FreezeCommand(request.tenantId(),
                request.caseNo(), request.mchNo(), request.amountFen(), claims.accountId()))));
    }

    @PostMapping("/v1/admin/dispute/case/evidence")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.DISPUTE_CASE_EVIDENCE)
    public Result<com.pay.milipay.recon.controller.dto.DisputeCaseVo> evidence(@RequestBody DisputeEvidenceRequest request) {
        requirePlatform();
        TokenClaims claims = SecurityContext.claims();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(com.pay.milipay.recon.controller.dto.DisputeCaseVo.of(disputeService.evidence(new DisputeService.EvidenceCommand(request.tenantId(),
                request.caseNo(), request.evidenceRef(), claims.accountId()))));
    }

    @PostMapping("/v1/admin/dispute/case/adjudicate")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.DISPUTE_CASE_ADJUDICATE)
    public Result<com.pay.milipay.recon.controller.dto.DisputeCaseVo> adjudicate(@RequestBody DisputeAdjudicateRequest request) {
        requirePlatform();
        TokenClaims claims = SecurityContext.claims();
        if (request == null || request.win() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(com.pay.milipay.recon.controller.dto.DisputeCaseVo.of(disputeService.adjudicate(new DisputeService.AdjudicateCommand(request.tenantId(),
                request.caseNo(), request.win(), request.conclusion(), claims.accountId()))));
    }

    @GetMapping("/v1/admin/dispute/cases")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.DISPUTE_CASE_READ)
    public Result<List<com.pay.milipay.recon.controller.dto.DisputeCaseVo>> list(@RequestParam("tenant_id") String tenantId,
                                            @RequestParam(required = false) String status) {
        requirePlatform();
        return ok(com.pay.milipay.recon.controller.dto.DisputeCaseVo.ofList(disputeService.list(tenantId, status)));
    }

    @GetMapping("/v1/admin/dispute/cases/{caseNo}")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.DISPUTE_CASE_DETAIL)
    public Result<com.pay.milipay.recon.controller.dto.DisputeCaseVo> detail(@PathVariable("caseNo") String caseNo,
                                        @RequestParam("tenant_id") String tenantId) {
        requirePlatform();
        return ok(com.pay.milipay.recon.controller.dto.DisputeCaseVo.of(disputeService.find(tenantId, caseNo)));
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != com.pay.milipay.isolation.context.DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }

    private <T> Result<T> ok(T data) {
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }
}
