package com.pay.milipay.route.controller.admin;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.route.controller.dto.SourceAllocationVo;
import com.pay.milipay.route.controller.dto.SourceGrantRequest;
import com.pay.milipay.route.controller.dto.SourceQuotaRequest;
import com.pay.milipay.route.controller.dto.SourceQuotaVo;
import com.pay.milipay.route.controller.dto.SourceRevokeRequest;
import com.pay.milipay.route.service.SourceAllocationService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * §4.10.4（第 1081–1094 行）号源分配管理入口。
 *
 * <p>两个视角（第 1092 行）：按号源看已分给谁、按商户看拿到哪些号源。
 * 分配是授权关系，所以有独立的授予/回收入口，不在号源表上改归属字段。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
public class SourceAllocationAdminController {

    private final SourceAllocationService service;

    public SourceAllocationAdminController(SourceAllocationService service) {
        this.service = service;
    }

    /** 视角一：某号源下的全部分配（第 1092 行）。 */
    @GetMapping("/v1/admin/source/allocations")
    @RequirePermission(PermissionCodes.CHANNEL_ALLOCATION_READ)
    public Result<List<SourceAllocationVo>> bySource(@RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(service.bySource(sourceNo).stream().map(SourceAllocationVo::of).toList(),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 视角二：某商户拿到的全部号源（第 1092 行）。 */
    @GetMapping("/v1/admin/source/allocations/by-merchant")
    @RequirePermission(PermissionCodes.CHANNEL_ALLOCATION_BY_MERCHANT)
    public Result<List<SourceAllocationVo>> byMerchant(@RequestParam("tenant_id") String tenantId,
                                                       @RequestParam(value = "mch_no", required = false)
                                                       String mchNo) {
        requirePlatform();
        return Result.ok(service.byMerchant(tenantId, mchNo).stream()
                        .map(SourceAllocationVo::of).toList(),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 分配额度（第 1083/1088/1089/1090 行）。 */
    @PostMapping("/v1/admin/source/allocation/grant")
    @RequirePermission(PermissionCodes.CHANNEL_ALLOCATION_GRANT)
    public Result<SourceAllocationVo> grant(@RequestBody SourceGrantRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.sourceNo() == null || request.mchNo() == null
                || request.tenantId() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(SourceAllocationVo.of(
                        service.grant(request.toCommand(claims.accountId()))),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 回收额度（第 1091 行：有在途拒绝回收）。 */
    @PostMapping("/v1/admin/source/allocation/revoke")
    @RequirePermission(PermissionCodes.CHANNEL_ALLOCATION_REVOKE)
    public Result<SourceAllocationVo> revoke(@RequestBody SourceRevokeRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.sourceNo() == null || request.mchNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(SourceAllocationVo.of(service.revoke(request.sourceNo(),
                        request.mchNo(), request.scene(), request.reason())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 额度视图（第 1090 行"已分配 / 可分配"）。 */
    @GetMapping("/v1/admin/source/allocation/quota")
    @RequirePermission(PermissionCodes.CHANNEL_ALLOCATION_QUOTA_READ)
    public Result<SourceQuotaVo> quota(@RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(SourceQuotaVo.of(service.quota(sourceNo)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 设置号源总额度与机动比例（第 1090 行；机动出厂 10%）。 */
    @PostMapping("/v1/admin/source/allocation/quota")
    @RequirePermission(PermissionCodes.CHANNEL_ALLOCATION_QUOTA)
    public Result<SourceQuotaVo> saveQuota(@RequestBody SourceQuotaRequest request) {
        requirePlatform();
        if (request == null || request.sourceNo() == null || request.totalQuotaFen() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(SourceQuotaVo.of(service.saveQuota(request.sourceNo(),
                        request.totalQuotaFen(), request.reserveRatioBp())),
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
