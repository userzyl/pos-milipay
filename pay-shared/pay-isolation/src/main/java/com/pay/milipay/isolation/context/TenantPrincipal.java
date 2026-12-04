package com.pay.milipay.isolation.context;

import java.util.Objects;

/**
 * 令牌解析后的主体声明。tenantId 是归属判定的唯一来源。
 *
 * @param tenantId 主体自身标识（服务商号/商户号/直连主体号/平台 0）
 * @param spNo     上级服务商号；直连为保留值 "0"；服务商为自身或空
 * @param scope    数据域
 * @param entry    登录入口，仅用于日志，不参与权限判定
 * @param userId   操作人
 */
public record TenantPrincipal(String tenantId, String spNo, DataScope scope, String entry, String userId) {

    public TenantPrincipal {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(scope, "scope");
        if (tenantId.isBlank()) {
            throw new IllegalArgumentException("tenantId must not be blank");
        }
    }

    public static TenantPrincipal platform(String operatorId) {
        return new TenantPrincipal("0", "0", DataScope.PLATFORM, "MGMT", operatorId);
    }
}
