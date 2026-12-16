package com.pay.milipay.identity.controller.merchant;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.identity.service.ViewAsState;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.IdentityApi;
import com.pay.milipay.contracts.identity.MeView;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * /v1/account/me。真令牌存在时查询账号并返回令牌声明；local/dev/test 无令牌时保留 mock。
 */
@RestController
@Profile("!prod")
public class AccountMockController {

    private final ObjectProvider<IdentityApi> identityApiProvider;
    private final ViewAsState viewAsState;

    public AccountMockController(ObjectProvider<IdentityApi> identityApiProvider, ViewAsState viewAsState) {
        this.identityApiProvider = identityApiProvider;
        this.viewAsState = viewAsState;
    }

    @GetMapping("/v1/account/me")
    public Result<Map<String, Object>> me() {
        TokenClaims claims = SecurityContext.claims();
        IdentityApi identityApi = identityApiProvider.getIfAvailable();
        if (claims != null && identityApi != null) {
            MeView view = identityApi.me(claims.accountId());
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("account", Map.of("id", view.userNo(), "name", view.loginName()));
            body.put("tenant", view.tenantId());
            body.put("roles", claims.roles());
            body.put("permissions", claims.permissions());
            body.put("data_scope", claims.dataScope().name());
            body.put("entry", claims.entry());
            body.put("readonly", claims.readonly() || viewAsState.active(claims.sessionId()));
            String target = viewAsState.target(claims.sessionId());
            if (target != null) {
                body.put("tenant", target);
            }
            return Result.ok(body, TraceContext.requestId(), TraceContext.traceId());
        }
        if (claims != null) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("account", Map.of("id", claims.accountId(), "name", claims.accountId()));
            body.put("tenant", claims.tenantId());
            body.put("roles", claims.roles());
            body.put("permissions", claims.permissions());
            body.put("data_scope", claims.dataScope().name());
            body.put("entry", claims.entry());
            body.put("readonly", claims.readonly());
            return Result.ok(body, TraceContext.requestId(), TraceContext.traceId());
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("account", Map.of("id", "mock-account", "name", "Mock Operator"));
        body.put("tenant", "0");
        body.put("roles", List.of("MOCK_ROLE"));
        body.put("permissions", List.of());
        body.put("data_scope", "PLATFORM");
        body.put("entry", "MGMT");
        body.put("readonly", false);
        return Result.ok(body, TraceContext.requestId(), TraceContext.traceId());
    }
}
