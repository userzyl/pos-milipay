package com.pay.milipay.identity.service;

import com.pay.milipay.common.api.PageResult;
import java.util.List;
import java.util.Map;

/**
 * 组织架构与人员分配（§3.9、§3.11、§5.6.3、§18.1）。
 *
 * <p>四种对象：部门树、岗位、人员组织归属/角色/岗位/数据域、角色数据范围。
 * 所有写操作要求调用方已完成权限码与租户归属校验，写后统一落 op_log。</p>
 */
public interface OrgService {

    /** 部门命令；id 为空表示新建。 */
    record DeptCommand(Long id, String tenantId, Long parentId, String name, String leader,
                       Integer sortNo, String status) {
    }

    /** 岗位命令；postCode 创建后不可改。 */
    record PostCommand(Long id, String tenantId, String postCode, String postName, Integer sortNo,
                       String status) {
    }

    /** 人员列表查询；deptId 为部门树选中节点时，Service 自动包含其子部门。 */
    record UserQuery(String tenantId, Long deptId, Long postId, String status, String keyword,
                     int page, int size) {
    }

    /**
     * 新建人员：账号 + 部门 + 岗位 + 角色 + 数据域。
     *
     * @param grantorPermissions 操作者权限子集校验用
     */
    record UserCreateCommand(String tenantId, String ownerType, String ownerNo, String loginName,
                             String realName, String mobile, Long deptId, List<Long> postIds,
                             List<String> roleCodes, String dataScope, String operatorScope,
                             List<String> grantorPermissions, String creatorUserNo) {
    }

    record UserEditCommand(String tenantId, String userNo, String realName, Long deptId,
                           String dataScope, String operatorScope, String operator) {
    }

    /** 启停：一个入口同时支持单个与批量；状态只能是 ACTIVE/DISABLED。 */
    record UserStatusCommand(String tenantId, List<String> userNos, String status, String reason,
                             boolean mobileVerified, String reviewer, String operator) {
    }

    record RoleAssignCommand(String tenantId, String userNo, List<String> roleCodes,
                             List<String> grantorPermissions, String operator) {
    }

    record PostAssignCommand(String tenantId, String userNo, List<Long> postIds, String operator) {
    }

    record DataScopeCommand(String tenantId, String userNo, String dataScope,
                            String operatorScope, String operator) {
    }

    /** 重置结果：不回明文，只回"已下发 + 首登改密"。 */
    record ResetResult(String userNo, boolean mustChangePassword, boolean delivered) {
    }

    List<Map<String, Object>> deptTree(String tenantId);

    Map<String, Object> createDept(DeptCommand command, String operator);

    Map<String, Object> updateDept(DeptCommand command, String operator);

    Map<String, Object> changeDeptStatus(Long id, String status, String tenantId, String operator);

    /** 逻辑删除；有子部门或人员时拒绝。 */
    Map<String, Object> deleteDept(Long id, String tenantId, String operator);

    List<Map<String, Object>> posts(String tenantId, String keyword, String status);

    Map<String, Object> createPost(PostCommand command, String operator);

    Map<String, Object> updatePost(PostCommand command, String operator);

    Map<String, Object> changePostStatus(Long id, String status, String tenantId, String operator);

    PageResult<Map<String, Object>> users(UserQuery query);

    Map<String, Object> createUser(UserCreateCommand command);

    Map<String, Object> updateUser(UserEditCommand command);

    Map<String, Object> changeUserStatus(UserStatusCommand command);

    ResetResult resetPassword(String tenantId, String userNo, String reason, String operator);

    Map<String, Object> assignRoles(RoleAssignCommand command);

    Map<String, Object> assignPosts(PostAssignCommand command);

    Map<String, Object> changeDataScope(DataScopeCommand command);

    Map<String, Object> roleDataScope(String tenantId, String roleCode);

    Map<String, Object> saveRoleDataScope(String tenantId, String roleCode, String scopeType,
                                          String operatorScope, String operator);
}
