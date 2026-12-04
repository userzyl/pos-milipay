package com.pay.milipay.boot.web;

import com.pay.milipay.boot.security.SecurityContext;
import com.pay.milipay.boot.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.notify.entity.OutboxMessagePO;
import com.pay.milipay.notify.service.NotifyService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 通知死信查询与重投（平台域，P2-09）。 */
@RestController
@ConditionalOnProperty(prefix = "pay.notify", name = "enabled", havingValue = "true")
public class NotifyAdminController {

    public record ResendRequest(String messageNo) {
    }

    public record EndpointStatusRequest(String tenantId, String endpointNo, boolean subscribe) {
    }

    private final NotifyService notifyService;

    public NotifyAdminController(NotifyService notifyService) {
        this.notifyService = notifyService;
    }

    @GetMapping("/v1/admin/notify/messages")
    public Result<List<OutboxMessagePO>> messages(
            @RequestParam(name = "status", required = false) String status) {
        requirePlatform();
        return Result.ok(notifyService.list(status), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/notify/resend")
    public Result<Void> resend(@RequestBody ResendRequest request) {
        requirePlatform();
        if (request == null || request.messageNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        notifyService.resend(request.messageNo());
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/notify/endpoint/status")
    public Result<Void> endpointStatus( EndpointStatusRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null || request.endpointNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if (request.subscribe()) {
            notifyService.subscribe(request.tenantId(), request.endpointNo());
        } else {
            notifyService.unsubscribe(request.tenantId(), request.endpointNo());
        }
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    private void requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
    }
}
