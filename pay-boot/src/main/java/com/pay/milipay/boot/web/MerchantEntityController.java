package com.pay.milipay.boot.web;

import com.pay.milipay.boot.security.SecurityContext;
import com.pay.milipay.boot.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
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
 * 22 张商户域表的通用管理入口。tenant 由令牌/平台参数决定，禁止客户端伪造归属；
 * app_secret 只返回 tail，密钥/证书密文不回显。专用审批/轮换流程仍走后续接口。
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantEntityController {

    private final MerchantEntityService service;

    public MerchantEntityController(MerchantEntityService service) {
        this.service = service;
    }

    @GetMapping("/v1/admin/merchant/entity/{type}")
    public Result<List<?>> adminList(@PathVariable("type") String type,
                                     @RequestParam("tenant_id") String tenantId) {
        requirePlatform();
        return Result.ok(service.list(type, tenantId), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/merchant/entity/{type}")
    public Result<Object> adminSave(@PathVariable("type") String type,
                                    @RequestParam("tenant_id") String tenantId,
                                    @RequestBody Map<String, Object> body) {
        requirePlatform();
        return Result.ok(service.save(type, body, tenantId), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/mch/entity/{type}")
    public Result<List<?>> mchList(@PathVariable("type") String type) {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) throw new BizException(CommonErrorCode.AUTH_INVALID);
        return Result.ok(service.list(type, claims.tenantId()), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/entity/{type}")
    public Result<Object> mchSave(@PathVariable("type") String type,
                                  @RequestBody Map<String, Object> body) {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) throw new BizException(CommonErrorCode.AUTH_INVALID);
        return Result.ok(service.save(type, body, claims.tenantId()), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/merchant/entity-types")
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
