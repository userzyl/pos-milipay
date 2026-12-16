package com.pay.milipay.merchant.controller.direct;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.merchant.service.AppCredentialService;
import com.pay.milipay.merchant.service.MerchantAdminService;
import com.pay.milipay.merchant.service.MerchantEntityService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 直连端应用（P-DM-04）：密钥只写不读，创建时仅返回一次明文。 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class DmAppController {

    public record AppCreateRequest(String appId, String appName, String notifyUrl,
                                   String sceneCodes, String ipWhitelist) {
    }

    private final MerchantEntityService entityService;
    private final MerchantAdminService merchantAdminService;
    private final MerchantQueryApi merchantQueryApi;
    private final AppCredentialService credentialService;

    public DmAppController(MerchantEntityService entityService,
                           MerchantAdminService merchantAdminService,
                           MerchantQueryApi merchantQueryApi,
                           AppCredentialService credentialService) {
        this.entityService = entityService;
        this.merchantAdminService = merchantAdminService;
        this.merchantQueryApi = merchantQueryApi;
        this.credentialService = credentialService;
    }

    @GetMapping("/v1/dm/apps")
    @RequirePermission(PermissionCodes.DM_APP_READ)
    public Result<List<?>> apps() {
        TokenClaims claims = requireDirect();
        return Result.ok(entityService.list("mch_app", claims.tenantId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/dm/apps")
    @RequirePermission(PermissionCodes.DM_APP_CREATE)
    public Result<Map<String, Object>> create(@RequestBody AppCreateRequest request) {
        TokenClaims claims = requireDirect();
        if (request == null || request.appName() == null
                || request.notifyUrl() == null || !request.notifyUrl().startsWith("https://")) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "应用名/回调必填且回调须为 HTTPS");
        }
        if (request.ipWhitelist() == null || request.ipWhitelist().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "IP 白名单为空即拒绝");
        }
        MerchantQueryApi.MerchantSnapshot mch = merchantQueryApi
                .findPrimaryByTenant(claims.tenantId())
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
        MerchantAdminService.AppView created = merchantAdminService.createApp(claims.tenantId(),
                mch.mchNo(), request.appId(),
                request.appName(), request.notifyUrl(), jsonArray(request.ipWhitelist()),
                jsonArray(request.sceneCodes()));
        String plaintext = UUID.randomUUID().toString().replace("-", "");
        String secretTail = credentialService.provisionSecretOnce(claims.tenantId(),
                created.appId(), plaintext);
        Map<String, Object> view = new LinkedHashMap<>();
        // S12：应用标识以服务端生成结果为准，回传客户端保存。
        view.put("app_id", created.appId());
        view.put("secret_tail", secretTail);
        view.put("app_secret", plaintext);
        return Result.ok(view, TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/dm/apps/rotate")
    @RequirePermission(PermissionCodes.DM_APP_ROTATE)
    public Result<AppCredentialService.SecretView> rotate(@RequestParam("app_id") String appId) {
        TokenClaims claims = requireDirect();
        return Result.ok(credentialService.rotateSecret(claims.tenantId(), appId),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 入参是逗号分隔或单值；DB 列是 JSON 数组，统一转换。 */
    private static String jsonArray(String value) {
        if (value == null || value.isBlank()) return "[]";
        String trimmed = value.trim();
        if (trimmed.startsWith("[")) return trimmed;
        String[] parts = trimmed.split(",");
        StringBuilder builder = new StringBuilder("[");
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) builder.append(',');
            builder.append('"').append(parts[i].trim().replace("\"", "")).append('"');
        }
        return builder.append(']').toString();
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
