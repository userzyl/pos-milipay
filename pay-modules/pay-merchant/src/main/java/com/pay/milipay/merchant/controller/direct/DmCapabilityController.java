package com.pay.milipay.merchant.controller.direct;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.merchant.service.DmSelfService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 直连商户自助：渠道签约 / 独立结算配置 / 合单 / 对账（P-DM-06..09，§7.1）。
 *
 * <p>数据域取令牌租户（DIRECT_MERCHANT），不接受请求体里的租户；对服务商完全不可见。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class DmCapabilityController {

    private final DmSelfService dmSelfService;
    private final MerchantQueryApi merchantQueryApi;

    public DmCapabilityController(DmSelfService dmSelfService, MerchantQueryApi merchantQueryApi) {
        this.dmSelfService = dmSelfService;
        this.merchantQueryApi = merchantQueryApi;
    }

    public record CombineRequest(@JsonProperty("enabled") Boolean enabled) {
    }

    @GetMapping("/v1/dm/channel-sign")
    @RequirePermission(PermissionCodes.DM_PROFILE_READ)
    public Result<DmSelfService.SignsView> channelSigns() {
        TokenClaims claims = requireDirect();
        return Result.ok(dmSelfService.signs(claims.tenantId(), currentMchNo(claims.tenantId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/dm/settle-config")
    @RequirePermission(PermissionCodes.DM_SETTLEMENT_READ)
    public Result<DmSelfService.SettleConfigView> settleConfig() {
        TokenClaims claims = requireDirect();
        return Result.ok(dmSelfService.settleConfig(claims.tenantId(),
                        currentMchNo(claims.tenantId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/dm/combine")
    @RequirePermission(PermissionCodes.DM_PROFILE_READ)
    public Result<DmSelfService.CombineView> combineStatus() {
        TokenClaims claims = requireDirect();
        return Result.ok(dmSelfService.combineStatus(claims.tenantId(),
                        currentMchNo(claims.tenantId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 合单开关：四前置缺一拒绝；关闭不受限制（停用前必须先关）。 */
    @PostMapping("/v1/dm/combine")
    @RequirePermission(PermissionCodes.DM_PROFILE_UPDATE)
    public Result<DmSelfService.CombineView> setCombine(@RequestBody CombineRequest request) {
        TokenClaims claims = requireDirect();
        if (request == null || request.enabled() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "enabled 必填");
        }
        return Result.ok(dmSelfService.setCombine(claims.tenantId(),
                        currentMchNo(claims.tenantId()), request.enabled(), claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /**
     * 直连对账批次：依赖对账域按商户/周期产出批次数据，本域没有该数据源。
     * 返回明确的"依赖未就绪"，不伪造空批次（空批次会被误读为"对账已完成且无差异"）。
     */
    @GetMapping("/v1/dm/recon")
    @RequirePermission(PermissionCodes.DM_SETTLEMENT_READ)
    public Result<List<Object>> recon() {
        requireDirect();
        throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                "直连对账批次依赖对账域（ReconApi 按周期产出），当前未装配，需批次4接线");
    }

    private String currentMchNo(String tenantId) {
        return merchantQueryApi.findPrimaryByTenant(tenantId)
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND))
                .mchNo();
    }

    private TokenClaims requireDirect() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.DIRECT_MERCHANT
                || claims.tenantId() == null || claims.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
