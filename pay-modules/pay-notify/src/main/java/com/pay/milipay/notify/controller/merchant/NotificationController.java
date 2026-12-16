package com.pay.milipay.notify.controller.merchant;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.notify.controller.dto.OutboxMessageVo;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.notify.service.NotifyService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 站内信（四端后台，P2-09）：按会话租户读取。 */
@RestController
@ConditionalOnProperty(prefix = "pay.notify", name = "enabled", havingValue = "true")
public class NotificationController {

    private final NotifyService notifyService;

    public NotificationController(NotifyService notifyService) {
        this.notifyService = notifyService;
    }

    @GetMapping("/v1/account/notifications")
    public Result<List<OutboxMessageVo>> list(
            @RequestParam(name = "limit", defaultValue = "20") int limit) {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) {
            throw new BizException(CommonErrorCode.AUTH_DECLARATION_MISSING);
        }
        return Result.ok(OutboxMessageVo.ofList(notifyService.inbox(claims.tenantId(), Math.min(limit, 100))),
                TraceContext.requestId(), TraceContext.traceId());
    }
}
