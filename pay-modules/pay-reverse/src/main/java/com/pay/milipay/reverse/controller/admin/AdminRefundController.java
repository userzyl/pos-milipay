package com.pay.milipay.reverse.controller.admin;

import com.pay.milipay.common.api.PageResult;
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
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台侧退款记录管理面（§9.9.8#3：当前只有商户侧入口，平台侧必须补齐）。
 *
 * <p>平台域 + 权限码：列表/详情用 {@code trade.refund.read}，重试用 {@code trade.refund.write}。
 * 所有查询只按显式 tenant_id 过滤；不传租户时由服务层拒绝跨租户全量。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.reverse", name = "enabled", havingValue = "true")
public class AdminRefundController {

    public record RetryRequest(String tenantId, String refundNo) {
    }

    private final RefundService refundService;

    public AdminRefundController(RefundService refundService) {
        this.refundService = refundService;
    }

    @GetMapping("/v1/admin/refunds")
    @RequirePermission(PermissionCodes.TRADE_REFUND_READ)
    public Result<PageResult<RefundService.RefundView>> refunds(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "pay_no", required = false) String payNo,
            @RequestParam(name = "refund_no", required = false) String refundNo,
            @RequestParam(name = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) java.time.LocalDateTime from,
            @RequestParam(name = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) java.time.LocalDateTime to,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        requirePlatform();
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "平台退款记录必须指定租户");
        }
        return Result.ok(refundService.pagePlatform(tenantId, status, payNo, refundNo,
                        from, to, page, pageSize),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/refunds/detail")
    @RequirePermission(PermissionCodes.TRADE_REFUND_READ)
    public Result<RefundService.RefundView> detail(@RequestParam("tenant_id") String tenantId,
                                                   @RequestParam("refund_no") String refundNo) {
        requirePlatform();
        return Result.ok(refundService.query(tenantId, refundNo, null),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** §9.4：失败退款按渠道要求重试（平台财务/运营动作，带权限码）。 */
    @PostMapping("/v1/admin/refunds/retry")
    @RequirePermission(PermissionCodes.TRADE_REFUND_WRITE)
    public Result<RefundService.RefundView> retry(@RequestBody RetryRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.tenantId() == null || request.refundNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(refundService.retry(request.tenantId(), request.refundNo(),
                        claims.accountId()),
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
