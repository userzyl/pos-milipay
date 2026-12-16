package com.pay.milipay.reverse.controller.merchant;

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
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 商户端退款（P-MC-03）：tenant/操作人只取令牌。 */
@RestController
@ConditionalOnProperty(prefix = "pay.reverse", name = "enabled", havingValue = "true")
public class MerchantRefundController {

    public record RefundApplyRequest(String payNo, String outRefundNo, Long amount,
                                     String reasonCode, String channelCode) {
    }

    public record RefundActionRequest(String refundNo) {
    }

    private final RefundService refundService;

    public MerchantRefundController(RefundService refundService) {
        this.refundService = refundService;
    }

    /** 兼容既有调用（无筛选参数）。 */
    public Result<List<RefundService.RefundView>> refunds() {
        return refunds(null, null);
    }

    @GetMapping("/v1/mch/refunds")
    @RequirePermission(PermissionCodes.MCH_REFUND_READ)
    public Result<List<RefundService.RefundView>> refunds(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "pay_no", required = false) String payNo) {
        TokenClaims claims = requireMerchant();
        if ((status != null && !status.isBlank()) || (payNo != null && !payNo.isBlank())) {
            return Result.ok(refundService.page(claims.tenantId(), status, payNo, 1, 200).list(),
                    TraceContext.requestId(), TraceContext.traceId());
        }
        return Result.ok(refundService.list(claims.tenantId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** §9.9.3：商户退款列表筛选 + 分页（保留原 List 入口兼容旧前端）。 */
    @GetMapping("/v1/mch/refunds/page")
    @RequirePermission(PermissionCodes.MCH_REFUND_READ)
    public Result<com.pay.milipay.common.api.PageResult<RefundService.RefundView>> refundPage(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "pay_no", required = false) String payNo,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        TokenClaims claims = requireMerchant();
        return Result.ok(refundService.page(claims.tenantId(), status, payNo, page, pageSize),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/mch/refunds/detail")
    @RequirePermission(PermissionCodes.MCH_REFUND_DETAIL)
    public Result<RefundService.RefundView> detail(@RequestParam("refund_no") String refundNo) {
        TokenClaims claims = requireMerchant();
        return Result.ok(refundService.query(claims.tenantId(), refundNo, null),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/refunds")
    @RequirePermission(PermissionCodes.MCH_REFUND_APPLY)
    public Result<RefundService.RefundView> apply(@RequestBody RefundApplyRequest request) {
        TokenClaims claims = requireMerchant();
        if (request == null || request.payNo() == null || request.outRefundNo() == null
                || request.amount() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(refundService.applyPending(new RefundService.ApplyCommand(
                        claims.tenantId(), request.payNo(), request.outRefundNo(), request.amount(),
                        request.reasonCode(), claims.accountId(), request.channelCode())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/refunds/approve")
    @RequirePermission(PermissionCodes.MCH_REFUND_APPROVE)
    public Result<RefundService.RefundView> approve(@RequestBody RefundActionRequest request) {
        TokenClaims claims = requireMerchant();
        if (request == null || request.refundNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(refundService.approve(claims.tenantId(), request.refundNo(), claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/refunds/execute")
    @RequirePermission(PermissionCodes.MCH_REFUND_EXECUTE)
    public Result<RefundService.RefundView> execute(@RequestBody RefundActionRequest request) {
        TokenClaims claims = requireMerchant();
        if (request == null || request.refundNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(refundService.execute(claims.tenantId(), request.refundNo(), claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requireMerchant() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.MERCHANT
                || claims.tenantId() == null || claims.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
