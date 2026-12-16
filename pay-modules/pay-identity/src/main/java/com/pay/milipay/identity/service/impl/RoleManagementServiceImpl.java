package com.pay.milipay.identity.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.identity.domain.PermissionExclusivity;
import com.pay.milipay.identity.domain.SelfServiceRolePolicy;
import com.pay.milipay.identity.mapper.IdentityGovernanceMapper;
import com.pay.milipay.identity.service.RoleManagementService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 租户自建角色实现（§3.9）。
 *
 * <p>为什么改权限必须生成版本：角色权限是"账号获得什么能力"的唯一来源，
 * 只覆盖当前值会让审计答不出"当时这个人能做什么"。版本表保存改前/改后快照，
 * 已登录会话在下一次令牌刷新时生效（停用/降权立即生效走账号侧 token_version）。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class RoleManagementServiceImpl implements RoleManagementService {

    private final IdentityGovernanceMapper mapper;

    public RoleManagementServiceImpl(IdentityGovernanceMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<Map<String, Object>> list(String tenantId) {
        requireTenant(tenantId);
        return mapper.findManagedRoles(tenantId);
    }

    @Override
    public List<String> publishedPermissions() {
        return mapper.findPublishedPermissions();
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> create(String tenantId, String ownerType, String roleCode,
                                      String roleName, String remark, List<String> permCodes,
                                      String operator) {
        requireTenant(tenantId);
        if (!SelfServiceRolePolicy.canCreate(ownerType)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "仅服务商/商户管理员可创建租户自建角色（§3.9）");
        }
        if (roleCode == null || !roleCode.matches("^[A-Z][A-Z0-9_]{2,63}$")) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "角色编码必须为大写字母/数字/下划线（3–64 位）");
        }
        if (roleName == null || roleName.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "角色名称必填");
        }
        if (mapper.findRoleByCode(tenantId, roleCode) != null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "角色编码已存在");
        }
        // 白名单 + 管理员子集 + 平台专属排除 + 互斥
        SelfServiceRolePolicy.assertGrantable(permCodes,
                mapper.findAdminPermissions(tenantId, ownerType));
        mapper.insertRole(tenantId, ownerType, roleCode, roleName, remark, operator);
        Map<String, Object> role = mapper.findRoleByCode(tenantId, roleCode);
        Long roleId = ((Number) role.get("roleId")).longValue();
        for (String perm : permCodes) {
            mapper.insertRolePermission(tenantId, roleId, perm, operator);
        }
        mapper.insertRoleVersion(tenantId, roleId, 1, toJson(permCodes), null, toJson(permCodes),
                operator, 0);
        return mapper.findRoleByCode(tenantId, roleCode);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> update(String tenantId, String roleCode, String roleName,
                                      String remark, List<String> permCodes, String operator) {
        requireTenant(tenantId);
        Map<String, Object> role = requireRole(tenantId, roleCode);
        boolean builtin = flag(role.get("builtin"));
        SelfServiceRolePolicy.assertEditable(builtin);
        if (!"ACTIVE".equals(String.valueOf(role.get("status")))) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "已停用角色不可修改权限，请先启用");
        }
        Long roleId = ((Number) role.get("roleId")).longValue();
        String ownerType = String.valueOf(role.get("ownerType"));
        List<String> before = mapper.findRolePermissions(tenantId, roleId);
        SelfServiceRolePolicy.assertGrantable(permCodes,
                mapper.findAdminPermissions(tenantId, ownerType));
        PermissionExclusivity.assertNoConflict(permCodes);
        if (roleName != null && !roleName.isBlank()) {
            mapper.updateRole(tenantId, roleCode, roleName, remark, operator);
        }
        mapper.deleteRolePermissions(tenantId, roleId);
        for (String perm : permCodes) {
            mapper.insertRolePermission(tenantId, roleId, perm, operator);
        }
        int nextVersion = nextVersion(tenantId, roleId);
        int affected = (int) mapper.countAccountsWithRoleId(tenantId, roleId);
        mapper.insertRoleVersion(tenantId, roleId, nextVersion, toJson(permCodes),
                toJson(before), toJson(permCodes), operator, affected);
        return mapper.findRoleByCode(tenantId, roleCode);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> disable(String tenantId, String roleCode, String operator) {
        requireTenant(tenantId);
        Map<String, Object> role = requireRole(tenantId, roleCode);
        SelfServiceRolePolicy.assertEditable(flag(role.get("builtin")));
        Long roleId = ((Number) role.get("roleId")).longValue();
        long accounts = mapper.countAccountsWithRoleId(tenantId, roleId);
        SelfServiceRolePolicy.assertNoAccountsBeforeDisable(accounts);
        mapper.updateRoleStatus(tenantId, roleCode, "DISABLED", operator);
        return mapper.findRoleByCode(tenantId, roleCode);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> enable(String tenantId, String roleCode, String operator) {
        requireTenant(tenantId);
        Map<String, Object> role = requireRole(tenantId, roleCode);
        SelfServiceRolePolicy.assertEditable(flag(role.get("builtin")));
        mapper.updateRoleStatus(tenantId, roleCode, "ACTIVE", operator);
        return mapper.findRoleByCode(tenantId, roleCode);
    }

    @Override
    public List<Map<String, Object>> versions(String tenantId, String roleCode) {
        requireTenant(tenantId);
        requireRole(tenantId, roleCode);
        return mapper.findRoleVersions(tenantId, roleCode);
    }

    /** 角色不可物理删除：任何删除请求都引导到停用（§3.9）。 */
    public void delete(String tenantId, String roleCode) {
        requireTenant(tenantId);
        requireRole(tenantId, roleCode);
        SelfServiceRolePolicy.assertNoPhysicalDelete();
    }

    private Map<String, Object> requireRole(String tenantId, String roleCode) {
        Map<String, Object> role = mapper.findRoleByCode(tenantId, roleCode);
        if (role == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "角色不存在: " + roleCode);
        }
        return role;
    }

    private int nextVersion(String tenantId, Long roleId) {
        Integer max = mapper.findMaxRoleVersion(tenantId, roleId);
        return max == null ? 1 : max + 1;
    }

    private static void requireTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "租户必填");
        }
    }

    private static boolean flag(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        return value instanceof Number n && n.intValue() != 0;
    }

    /** 轻量 JSON 数组（权限码只含字母/点，无需转义）。 */
    private static String toJson(List<String> values) {
        if (values == null) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(values.get(i)).append('"');
        }
        return sb.append(']').toString();
    }
}
