package com.pay.milipay.contracts.identity;

import java.util.List;

/**
 * 认证成功后的账号视图。令牌由入口层签发，本契约不携带密码/令牌。
 */
public record AuthUser(String userNo, String tenantId, String ownerType, String spNo,
                       String loginName, List<String> roles, List<String> permissions,
                       boolean pwdMustChange) {

    public AuthUser {
        roles = roles == null ? List.of() : List.copyOf(roles);
        permissions = permissions == null ? List.of() : List.copyOf(permissions);
    }
}
