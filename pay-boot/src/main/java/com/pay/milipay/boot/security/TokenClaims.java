package com.pay.milipay.boot.security;

import com.pay.milipay.isolation.context.DataScope;
import java.time.Instant;
import java.util.List;

/**
 * 令牌声明（02/06 §3.1）。缺任一必填声明即拒绝，不做默认放行。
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
