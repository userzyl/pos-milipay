package com.pay.milipay.isolation.security;

import com.pay.milipay.isolation.context.DataScope;
import java.time.Instant;
import java.util.List;

/**
 * 令牌声明（02/06 §3.1）。缺任一必填声明即拒绝，不做默认放行。
 *
 * <p>{@code permissions} 不进入签发的 Cookie：登录/刷新签发时为空，请求期由
 * {@code AuthGuardFilter} 按服务端会话实时回填。全量权限码编码进令牌会让 240+ 码的
 * ADMIN Cookie 超过浏览器 4KB 上限（B6A-P1-1）。</p>
 */
public record TokenClaims(String accountId,
                          String tenantId,
                          String spNo,
                          List<String> roles,
                          List<String> permissions,
                          DataScope dataScope,
                          String entry,
                          String mode,
                          long issuedAt,
                          long expiresAt,
                          int version,
                          String sessionId,
                          boolean readonly,
                          boolean pwdMustChange) {

    public TokenClaims {
        roles = roles == null ? List.of() : List.copyOf(roles);
        permissions = permissions == null ? List.of() : List.copyOf(permissions);
    }

    public boolean expired(Instant now) {
        return Instant.ofEpochSecond(expiresAt).isBefore(now);
    }

    public boolean structurallyComplete() {
        return accountId != null && !accountId.isBlank()
                && tenantId != null && !tenantId.isBlank()
                && dataScope != null
                && !roles.isEmpty();
    }
}
