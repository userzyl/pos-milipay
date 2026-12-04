package com.pay.milipay.boot.web;

import com.pay.milipay.boot.security.SecurityContext;
import com.pay.milipay.boot.security.TokenClaims;
import com.pay.milipay.boot.security.ViewAsState;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.IdentityApi;
import com.pay.milipay.isolation.context.DataScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 只看模式进入/退出。进入与退出都必须二次验证（当前密码），并各写一条审计；
 * 进入后所有写操作由入口过滤器拒绝（403），不允许“先写后提示”。
 */
@RestController
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class ViewAsController {

    private static final Logger AUDIT = LoggerFactory.getLogger("AUDIT");

    public record ViewAsRequest(String targetTenantId, String action, String password) {
    }

    private final IdentityApi identityApi;
    private final ViewAsState state;

    public ViewAsController(IdentityApi identityApi, ViewAsState state) {
        this.identityApi = identityApi;
        this.state = state;
    }

    @PostMapping("/v1/admin/view-as")
    public Result<Void> viewAs(@RequestBody ViewAsRequest request) {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        if (request == null || request.action() == null || request.password() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if (!identityApi.verifyPassword(claims.accountId(), request.password())) {
            throw new BizException(CommonErrorCode.AUTH_INVALID);
        }
        if ("ENTER".equalsIgnoreCase(request.action())) {
            if (request.targetTenantId() == null || request.targetTenantId().isBlank()) {
                throw new BizException(CommonErrorCode.PARAM_MISSING);
            }
            state.enter(claims.sessionId(), request.targetTenantId());
            AUDIT.info("action=VIEW_AS_ENTER actor={} target={}", claims.accountId(), request.targetTenantId());
        } else if ("EXIT".equalsIgnoreCase(request.action())) {
            state.exit(claims.sessionId());
            AUDIT.info("action=VIEW_AS_EXIT actor={} target={}", claims.accountId(),
                    request.targetTenantId() == null ? state.target(claims.sessionId()) : request.targetTenantId());
        } else {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }
}
