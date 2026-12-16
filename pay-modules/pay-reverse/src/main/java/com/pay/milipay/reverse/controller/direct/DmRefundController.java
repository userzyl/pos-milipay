package com.pay.milipay.reverse.controller.direct;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.reverse.service.RefundService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 直连端退款申请（P-DM-02）：tenant/操作人只取令牌。 */
@RestController
@ConditionalOnProperty(prefix = "pay.reverse", name = "enabled", havingValue = "true")
public class DmRefundController {

    public record RefundApplyRequest(String payNo, String outRefundNo, Long amount, String reasonCode) {
    }

    private final RefundService refundService;

    public DmRefundController(RefundService refundService) {
        this.refundService = refundService;
    }

    @PostMapping("/v1/dm/refunds")
    @RequirePermission(PermissionCodes.DM_REFUND_APPLY)
    public Result<RefundService.RefundView> apply(@RequestBody RefundApplyRequest request) {
        TokenClaims claims = requireDirect();
        if (request == null || request.payNo() == null || request.outRefundNo() == null
                || request.amount() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(refundService.applyPending(new RefundService.ApplyCommand(
                        claims.tenantId(), request.payNo(), request.outRefundNo(), request.amount(),
                        request.reasonCode(), claims.accountId(), null)),
                TraceContext.requestId(), TraceContext.traceId());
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
