package com.pay.milipay.boot.web;

import com.pay.milipay.boot.security.SecurityContext;
import com.pay.milipay.boot.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.merchant.service.MerchantAdminService;
import com.pay.milipay.merchant.service.MerchantAdminService.ApplyCommand;
import com.pay.milipay.merchant.service.MerchantAdminService.ApplyView;
import com.pay.milipay.merchant.service.MerchantAdminService.MchView;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商户管理/进件接口。管理端只允许平台域；商户端 tenant 只从令牌取，不信任客户端 tenant_id。
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantController {

    public record StepRequest(String applyNo, String targetStep) {
    }

    private final MerchantAdminService service;

    public MerchantController(MerchantAdminService service) {
        this.service = service;
    }

    @GetMapping("/v1/admin/mch/list")
    public Result<List<MchView>> merchants(@RequestParam(name = "status", required = false) String status) {
        requirePlatform();
        return Result.ok(service.merchants(status), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/mch/detail")
    public Result<MchView> merchant(@RequestParam("tenant_id") String tenantId,
                                    @RequestParam("mch_no") String mchNo) {
        requirePlatform();
        return Result.ok(service.merchant(tenantId, mchNo), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/mch/applyments")
    public Result<List<ApplyView>> applyments(@RequestParam("tenant_id") String tenantId,
                                              @RequestParam(name = "mch_no", required = false) String mchNo) {
        requirePlatform();
        return Result.ok(service.applyments(tenantId, mchNo), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/mch/apply/advance")
    public Result<ApplyView> advance(@RequestBody StepRequest request) {
        requirePlatform();
        if (request == null || request.applyNo() == null || request.targetStep() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.advance(request.applyNo(), request.targetStep()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/apply")
    public Result<ApplyView> apply(@RequestBody ApplyCommand command) {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) throw new BizException(CommonErrorCode.AUTH_INVALID);
        return Result.ok(service.createApplyment(claims.tenantId(), command),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/mch/apply/list")
    public Result<List<ApplyView>> myApplyments(@RequestParam(name = "mch_no", required = false) String mchNo) {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) throw new BizException(CommonErrorCode.AUTH_INVALID);
        return Result.ok(service.applyments(claims.tenantId(), mchNo),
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
