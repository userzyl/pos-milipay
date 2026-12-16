package com.pay.milipay.identity.domain;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.identity.PermissionCodes;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 租户自建角色边界（§3.9 第 543–549 行）。
 *
 * <p>四条边界，缺一条就会变成"租户自造权限"：</p>
 * <ol>
 *   <li>权限点只能从平台已发布白名单勾选，不得自造权限码；</li>
 *   <li>必须是「该主体管理员角色」权限集合的子集；</li>
 *   <li>不得包含平台专属权限（渠道配置、成本、路由、密钥重置）；</li>
 *   <li>不可删除只停用；停用前必须把持有账号迁走。</li>
 * </ol>
 */
public final class SelfServiceRolePolicy {

    /** 平台专属权限：永不下放给租户自建角色。 */
    public static final Set<String> PLATFORM_EXCLUSIVE = Set.copyOf(List.of(
            PermissionCodes.CHANNEL_CONFIG_WRITE,
            PermissionCodes.CHANNEL_COST_READ,
            PermissionCodes.CHANNEL_COST_WRITE,
            PermissionCodes.ROUTE_RULE_WRITE,
            PermissionCodes.ROUTE_WEIGHT_WRITE,
            PermissionCodes.ROUTE_DEGRADE_WRITE,
            PermissionCodes.MERCHANT_APP_KEY_RESET,
            PermissionCodes.CHANNEL_CREDENTIAL_WRITE,
            PermissionCodes.CHANNEL_AUTHTOKEN_WRITE,
            PermissionCodes.CHANNEL_CREDENTIAL_ACTIVATE,
            PermissionCodes.GOV_ACCOUNT_CREATE,
            PermissionCodes.GOV_ROLE_CREATE,
            PermissionCodes.GOV_ROLE_EDIT,
            PermissionCodes.GOV_ROLE_DISABLE,
            PermissionCodes.SAAS_PLAN_WRITE,
            PermissionCodes.SAAS_TENANT_CREATE,
            PermissionCodes.SAAS_BILL_WRITE));

    /** 自建角色允许的租户类型。 */
    private static final Set<String> TENANT_OWNER_TYPES = Set.of("SP", "MCH");

    private SelfServiceRolePolicy() {
    }

    /** 该主体能否自建角色（平台角色用模板，不由租户自建）。 */
    public static boolean canCreate(String ownerType) {
        return ownerType != null && TENANT_OWNER_TYPES.contains(ownerType.toUpperCase());
    }

    /**
     * 校验新建/修改角色的权限集合。
     *
     * @param codes      提交的权限码
     * @param adminCodes 该主体管理员角色当前持有的权限码（上界）
     * @throws BizException 越界、含平台专属码或不是管理员角色的子集
     */
    public static void assertGrantable(Collection<String> codes, Collection<String> adminCodes) {
        if (codes == null || codes.isEmpty()) {
            // 允许建"空权限"角色？不允许：空角色等于占位，无法审计其能力。
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "自建角色至少选择一个权限点（§3.9）");
        }
        Set<String> requested = new LinkedHashSet<>(codes);
        List<String> unknown = requested.stream()
                .filter(code -> code == null || !PermissionCodes.ALL.contains(code))
                .toList();
        if (!unknown.isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "权限点不在平台已发布白名单：" + String.join("、", unknown) + "（§3.9）");
        }
        List<String> platformOnly = requested.stream()
                .filter(PLATFORM_EXCLUSIVE::contains).toList();
        if (!platformOnly.isEmpty()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "自建角色不得包含平台专属权限：" + String.join("、", platformOnly) + "（§3.9）");
        }
        Set<String> admin = adminCodes == null ? Set.of() : new LinkedHashSet<>(adminCodes);
        List<String> beyond = requested.stream().filter(code -> !admin.contains(code)).toList();
        if (!beyond.isEmpty()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "自建角色必须是管理员角色的子集，越界权限：" + String.join("、", beyond)
                            + "（§3.9）");
        }
        // 互斥约束同样适用于角色：角色最终会授予账号。
        PermissionExclusivity.assertNoConflict(requested);
    }

    /** 内置角色不可改权限；租户自建角色才可写。 */
    public static void assertEditable(boolean builtin) {
        if (builtin) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "内置角色不可修改权限，请复制为租户自建角色后再调整（§3.9）");
        }
    }

    /**
     * 停用前必须迁移持有账号。
     *
     * @param accountCount 仍持有该角色的账号数
     * @throws BizException 仍有账号持有
     */
    public static void assertNoAccountsBeforeDisable(long accountCount) {
        if (accountCount > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "仍有 " + accountCount + " 个账号持有该角色，请先迁移到其他角色再停用（§3.9）");
        }
    }

    /** 角色不可物理删除，只能停用（§3.9）。 */
    public static void assertNoPhysicalDelete() {
        throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                "角色不可删除，只能停用；停用前必须迁移持有账号（§3.9）");
    }
}
