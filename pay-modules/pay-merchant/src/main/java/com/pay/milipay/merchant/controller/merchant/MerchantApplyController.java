package com.pay.milipay.merchant.controller.merchant;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.merchant.service.MerchantAdminService;
import com.pay.milipay.merchant.service.MerchantAdminService.ApplyCommand;
import com.pay.milipay.merchant.service.MerchantAdminService.ApplyView;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商户侧进件入口。tenant 只从令牌取，不信任客户端 tenant_id。
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantApplyController {

    private final MerchantAdminService service;

    public MerchantApplyController(MerchantAdminService service) {
        this.service = service;
    }

    @PostMapping("/v1/mch/apply")
    @RequirePermission(PermissionCodes.MCH_APPLY_WRITE)
    public Result<ApplyView> apply(@RequestBody ApplyCommand command) {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) throw new BizException(CommonErrorCode.AUTH_INVALID);
        return Result.ok(service.createApplyment(claims.tenantId(), command),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/mch/apply/list")
    @RequirePermission(PermissionCodes.MCH_APPLY_READ)
    public Result<List<ApplyView>> myApplyments(@RequestParam(name = "mch_no", required = false) String mchNo) {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) throw new BizException(CommonErrorCode.AUTH_INVALID);
        return Result.ok(service.applyments(claims.tenantId(), mchNo),
                TraceContext.requestId(), TraceContext.traceId());
    }
}
