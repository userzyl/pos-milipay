package com.pay.milipay.merchant.controller.admin;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.merchant.service.MerchantEntityService;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 22 张商户域表的平台管理入口；商户侧入口拆分到 MerchantEntityController。
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantEntityAdminController {

    private final MerchantEntityService service;

    public MerchantEntityAdminController(MerchantEntityService service) {
        this.service = service;
    }

    @GetMapping("/v1/admin/merchant/entity/{type}")
    @RequirePermission(PermissionCodes.MERCHANT_ENTITY_READ)
    public Result<List<?>> adminList(@PathVariable("type") String type,
                                     @RequestParam("tenant_id") String tenantId) {
        requirePlatform();
        return Result.ok(service.list(type, tenantId), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/merchant/entity/{type}")
    @RequirePermission(PermissionCodes.MERCHANT_PROFILE_WRITE)
    public Result<Object> adminSave(@PathVariable("type") String type,
                                    @RequestParam("tenant_id") String tenantId,
                                    @RequestBody Map<String, Object> body) {
        requirePlatform();
        return Result.ok(service.save(type, body, tenantId), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/merchant/entity-types")
    @RequirePermission(PermissionCodes.MERCHANT_ENTITY_TYPE_READ)
    public Result<List<String>> types() {
        requirePlatform();
        return Result.ok(service.supportedTypes(), TraceContext.requestId(), TraceContext.traceId());
    }

    private void requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
    }
}
