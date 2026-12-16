package com.pay.milipay.merchant.controller.admin;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.merchant.service.MerchantAdminService;
import com.pay.milipay.merchant.service.MerchantAdminService.AppView;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.pay.milipay.merchant.controller.dto.*;

/** 开放平台应用管理（P-OP-09）：平台运营查看/启停，不返回密钥明文。 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class OpenAdminController {

    private final MerchantAdminService service;

    public OpenAdminController(MerchantAdminService service) {
        this.service = service;
    }

    @GetMapping("/v1/admin/open/apps")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.OPEN_APP_READ)
    public Result<PageResult<AppView>> apps(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        requirePlatform();
        return Result.ok(service.appPage(tenantId, status, keyword, page, pageSize),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/open/apps/detail")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.OPEN_APP_DETAIL)
    public Result<AppView> app(@RequestParam("tenant_id") String tenantId,
                               @RequestParam("app_id") String appId) {
        requirePlatform();
        return Result.ok(service.appDetail(tenantId, appId),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/open/apps/options")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.OPEN_APP_OPTIONS)
    public Result<List<AppView>> options(@RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return Result.ok(service.appOptions(tenantId), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/open/apps/status")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.OPEN_APP_STATUS)
    public Result<AppView> status(@RequestBody AppStatusRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null || request.appId() == null
                || request.status() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.changeAppStatus(request.tenantId(), request.appId(), request.status()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private void requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
    }
}
