package com.pay.milipay.contracts.identity;

import java.util.List;

/**
 * 登录成功响应。令牌只走 HttpOnly Cookie，不在此返回（02/06 §3.4）。
 */
public record LoginResponse(String accountId, String tenantId, String tenantCode, Entry entry,
                            List<String> roles, List<String> permissions,
                            String dataScope, boolean readonly, boolean pwdMustChange) {

    public LoginResponse {
        roles = roles == null ? List.of() : List.copyOf(roles);
        permissions = permissions == null ? List.of() : List.copyOf(permissions);
    }
}
