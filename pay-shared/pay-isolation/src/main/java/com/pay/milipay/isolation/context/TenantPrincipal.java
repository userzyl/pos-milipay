package com.pay.milipay.isolation.context;

import java.util.Objects;

/**
 * 租户主体，tenantId 是隔离判定的唯一来源。
 *
 * @param tenantId     租户标识（服务商租户/商户租户/直连租户/平台 0）
 * @param spNo         上级服务商号；直连为固定值 "0"，其他可为空
 * @param scope        数据域
 * @param entry        登录入口（仅用于审计与授权判定）
 * @param userId       操作人
 * @param platformRole 平台受限角色；非 PLATFORM 主体恒为 SYSTEM（M04）
 */
public record TenantPrincipal(String tenantId, String spNo, DataScope scope, String entry,
                              String userId, PlatformRole platformRole) {

    public TenantPrincipal {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(scope, "scope");
        if (tenantId.isBlank()) {
            throw new IllegalArgumentException("tenantId must not be blank");
        }
        if (platformRole == null) {
            platformRole = PlatformRole.SYSTEM;
        }
    }

    /** 兼容 5 参构造：平台主体默认 SYSTEM 角色（改造前行为）。 */
    public TenantPrincipal(String tenantId, String spNo, DataScope scope, String entry,
                           String userId) {
        this(tenantId, spNo, scope, entry, userId, PlatformRole.SYSTEM);
    }

    public static TenantPrincipal platform(String operatorId) {
        return new TenantPrincipal("0", "0", DataScope.PLATFORM, "MGMT", operatorId,
                PlatformRole.SYSTEM);
    }

    /** 受限平台主体：仅白名单表可跨租户访问（M04）。 */
    public static TenantPrincipal platform(PlatformRole role, String operatorId) {
        return new TenantPrincipal("0", "0", DataScope.PLATFORM, "MGMT", operatorId,
                role == null ? PlatformRole.SYSTEM : role);
    }

    /**
     * 系统代某租户执行（M04 回调收敛）：以指定租户与数据域构造主体，
     * 仍记 userId=SYSTEM 便于审计；调用方必须用 {@link TenantContext#runAs} 限定作用域。
     */
    public static TenantPrincipal systemActAs(String tenantId, DataScope scope) {
        return new TenantPrincipal(tenantId, null, scope, "SYSTEM_ACT_AS", "SYSTEM",
                PlatformRole.SYSTEM);
    }
}
