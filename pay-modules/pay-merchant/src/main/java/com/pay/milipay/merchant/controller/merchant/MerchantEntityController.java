package com.pay.milipay.merchant.controller.merchant;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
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
import org.springframework.web.bind.annotation.RestController;

/**
 * 商户域表的商户侧入口。tenant 只从令牌取，禁止客户端伪造归属。
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantEntityController {

    /** 商户侧只允许维护门店/终端/应用；费率、结算账户、保证金等必须走专用审批接口。 */
    private static final java.util.Set<String> ALLOWED_TYPES =
            java.util.Set.of("store", "terminal", "mch_app");

    private final MerchantEntityService service;

    public MerchantEntityController(MerchantEntityService service) {
        this.service = service;
    }

    @GetMapping("/v1/mch/entity/{type}")
    @RequirePermission(PermissionCodes.MCH_ENTITY_READ)
    public Result<List<?>> mchList(@PathVariable("type") String type) {
        requireAllowedType(type);
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) throw new BizException(CommonErrorCode.AUTH_INVALID);
        return Result.ok(service.list(type, claims.tenantId()), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/entity/{type}")
    @RequirePermission(PermissionCodes.MCH_ENTITY_WRITE)
    public Result<Object> mchSave(@PathVariable("type") String type,
                                  @RequestBody Map<String, Object> body) {
        requireAllowedType(type);
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) throw new BizException(CommonErrorCode.AUTH_INVALID);
        return Result.ok(service.save(type, body, claims.tenantId()), TraceContext.requestId(), TraceContext.traceId());
    }

    private static void requireAllowedType(String type) {
        if (!ALLOWED_TYPES.contains(type)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "商户侧不支持维护该实体: " + type);
        }
    }
}
