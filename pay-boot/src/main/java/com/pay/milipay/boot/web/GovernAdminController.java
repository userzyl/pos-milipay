package com.pay.milipay.boot.web;

import com.pay.milipay.boot.security.SecurityContext;
import com.pay.milipay.boot.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.govern.entity.ApprovalOrderPO;
import com.pay.milipay.govern.entity.ConfigItemPO;
import com.pay.milipay.govern.entity.SaasEntitlementPO;
import com.pay.milipay.govern.entity.SaasPlanPO;
import com.pay.milipay.govern.service.GovernQueryService;
import com.pay.milipay.isolation.context.DataScope;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 治理域管理查询（P2-12）。 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class GovernAdminController {

    private final GovernQueryService queryService;

    public GovernAdminController(GovernQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/v1/admin/govern/approvals")
    public Result<List<ApprovalOrderPO>> approvals(
            @RequestParam(name = "status", required = false) String status) {
        requirePlatform();
        return ok(queryService.approvals(status));
    }

    @GetMapping("/v1/admin/govern/configs")
    public Result<List<ConfigItemPO>> configs(
            @RequestParam(name = "scope_type", required = false) String scopeType) {
        requirePlatform();
        return ok(queryService.configs(scopeType));
    }

    @GetMapping("/v1/admin/govern/plans")
    public Result<List<SaasPlanPO>> plans() {
        requirePlatform();
        return ok(queryService.plans());
    }

    @GetMapping("/v1/admin/govern/entitlements")
    public Result<List<SaasEntitlementPO>> entitlements(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(queryService.entitlements(tenantId));
    }

    private void requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
    }

    private <T> Result<T> ok(T data) {
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }
}
