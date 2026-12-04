package com.pay.milipay.boot.web;

import com.pay.milipay.access.web.OpenApiSignatureFilter;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.reverse.service.RefundService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 退款入口（P2-08）。租户来自已验签应用，不从请求体取。 */
@RestController
@ConditionalOnProperty(prefix = "pay.reverse", name = "enabled", havingValue = "true")
public class RefundController {

    public record ApplyRequest(String payNo, String outRefundNo, Long amount, String reasonCode) {
    }

    private final RefundService refundService;

    public RefundController(RefundService refundService) {
        this.refundService = refundService;
    }

    @PostMapping("/v1/refund/apply")
    public Result<RefundService.RefundView> apply(@RequestBody ApplyRequest request,
                                                  HttpServletRequest httpRequest) {
        if (request == null || request.amount() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String tenantId = attr(httpRequest, OpenApiSignatureFilter.ATTR_TENANT_ID);
        String appId = attr(httpRequest, OpenApiSignatureFilter.ATTR_APP_ID);
        if (tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.SIGN_INVALID);
        }
        return Result.ok(refundService.apply(new RefundService.ApplyCommand(tenantId,
                request.payNo(), request.outRefundNo(), request.amount(), request.reasonCode(),
                appId, null)), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/refund/query")
    public Result<RefundService.RefundView> query(
            @RequestParam(name = "refund_no", required = false) String refundNo,
            @RequestParam(name = "out_refund_no", required = false) String outRefundNo,
            HttpServletRequest httpRequest) {
        String tenantId = attr(httpRequest, OpenApiSignatureFilter.ATTR_TENANT_ID);
        if (tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.SIGN_INVALID);
        }
        return Result.ok(refundService.query(tenantId, refundNo, outRefundNo),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private static String attr(HttpServletRequest request, String name) {
        Object value = request.getAttribute(name);
        return value == null ? "" : value.toString();
    }
}
