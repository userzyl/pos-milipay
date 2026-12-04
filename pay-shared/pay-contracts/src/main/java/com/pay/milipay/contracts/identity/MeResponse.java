package com.pay.milipay.contracts.identity;

import java.util.List;

/**
 * /v1/account/me 响应（F15 G2 未确认前仅内部冻结，不对外承诺字段）。
 */
public record MeResponse(String accountId, String accountName, String tenantId, Entry entry,
                         List<String> roles, List<String> permissions,
                         String dataScope, boolean readonly) {

    public MeResponse {
        roles = roles == null ? List.of() : List.copyOf(roles);
        permissions = permissions == null ? List.of() : List.copyOf(permissions);
    }
}
