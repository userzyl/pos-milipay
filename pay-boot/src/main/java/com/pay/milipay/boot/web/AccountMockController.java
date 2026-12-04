package com.pay.milipay.boot.web;

import com.pay.milipay.boot.security.SecurityContext;
import com.pay.milipay.boot.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.trace.TraceContext;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * /v1/account/me。真令牌存在时返回令牌声明；F15 G2 未确认前，local/dev/test 无令牌时返回 mock。
 */
@RestController
@Profile("!prod")
public class AccountMockController {

    @GetMapping("/v1/account/me")
    public Result<Map<String, Object>> me() {
        TokenClaims claims = SecurityContext.claims();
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
