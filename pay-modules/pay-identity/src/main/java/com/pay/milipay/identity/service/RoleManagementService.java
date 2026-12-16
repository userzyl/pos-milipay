package com.pay.milipay.identity.service;

import java.util.List;
import java.util.Map;

/**
 * 租户自建角色（§3.9 第 543–549 行）。
 *
 * <p>平台角色用预置模板；服务商/商户管理员可自建岗位细分角色。所有写操作必须满足
 * 白名单、管理员子集、平台专属排除、互斥约束、版本留痕五项。</p>
 */
public interface RoleManagementService {

    /** 角色列表（含 builtin / 权限数 / 持有账号数）。 */
    List<Map<String, Object>> list(String tenantId);

    /** 平台已发布权限点白名单（前端勾选来源）。 */
    List<String> publishedPermissions();

    /**
     * 新建自建角色。
     *
     * @param permCodes 勾选的权限点（必须是管理员角色子集）
     * @return 新角色
     */
    Map<String, Object> create(String tenantId, String ownerType, String roleCode, String roleName,
                               String remark, List<String> permCodes, String operator);

    /** 修改角色：生成新版本并留痕（改前/改后/改动人/影响账号数）。 */
    Map<String, Object> update(String tenantId, String roleCode, String roleName, String remark,
                               List<String> permCodes, String operator);

    /** 停用：不可删除；停用前必须迁移持有账号。 */
    Map<String, Object> disable(String tenantId, String roleCode, String operator);

    /** 启用（停用反向操作，不恢复历史权限集合）。 */
    Map<String, Object> enable(String tenantId, String roleCode, String operator);

    /** 版本历史。 */
    List<Map<String, Object>> versions(String tenantId, String roleCode);
}
