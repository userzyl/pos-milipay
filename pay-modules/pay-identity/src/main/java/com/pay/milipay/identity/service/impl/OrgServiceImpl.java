package com.pay.milipay.identity.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.govern.LogWriteApi;
import com.pay.milipay.identity.domain.DataScopePolicy;
import com.pay.milipay.identity.domain.OrgTreeBuilder;
import com.pay.milipay.identity.domain.PermissionExclusivity;
import com.pay.milipay.identity.mapper.OrgMapper;
import com.pay.milipay.identity.service.AccountLifecycleService;
import com.pay.milipay.identity.service.OrgService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 组织架构 / 人员分配实现（§3.9、§3.11、§5.6.3、§18.1）。
 *
 * <p>三条边界：</p>
 * <ol>
 *   <li>所有 SQL 带 tenant_id，部门/岗位/角色必须属于同一租户；</li>
 *   <li>授予角色的权限并集必须是操作者权限子集，并过互斥校验；</li>
 *   <li>写后统一落 op_log（改前/改后/操作人/影响账号数）。</li>
 * </ol>
 */
@Service
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class OrgServiceImpl implements OrgService {

    private static final Set<String> DEPT_STATUSES = Set.of("ACTIVE", "DISABLED");
    private static final Set<String> USER_STATUSES = Set.of("ACTIVE", "DISABLED");
    private static final ObjectMapper JSON = new ObjectMapper();

    private final OrgMapper mapper;
    private final AccountLifecycleService accountLifecycleService;

    /** op_log 由治理域实现；未装配/写失败不得阻断组织配置主链路。 */
    @Autowired(required = false)
    private ObjectProvider<LogWriteApi> logWriteApiProvider;

    public OrgServiceImpl(OrgMapper mapper, AccountLifecycleService accountLifecycleService) {
        this.mapper = mapper;
        this.accountLifecycleService = accountLifecycleService;
    }

    @Override
    public List<Map<String, Object>> deptTree(String tenantId) {
        return OrgTreeBuilder.build(mapper.findDepts(requireTenant(tenantId)));
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> createDept(DeptCommand command, String operator) {
        Map<String, Object> menu = deptRow(command, operator);
        String name = text(menu.get("name"));
        assertDeptName(name);
        if (mapper.countDeptName(text(menu.get("tenantId")), name, null) > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "部门名称在租户内已存在：" + name);
        }
        assertParent(text(menu.get("tenantId")), null, command.parentId());
        mapper.insertDept(menu);
        Long deptId = mapper.findDeptIdByName(text(menu.get("tenantId")), name);
        Map<String, Object> saved = mapper.findDept(text(menu.get("tenantId")), deptId);
        audit(text(menu.get("tenantId")), operator, "ORG_DEPT", "DEPT_CREATE", name, null, saved);
        return saved;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> updateDept(DeptCommand command, String operator) {
        if (command == null || command.id() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "部门 id 必填");
        }
        Map<String, Object> before = requireDept(command.id(), command.tenantId());
        String tenantId = text(before.get("tenant_id"));
        String name = trim(command.name());
        assertDeptName(name);
        if (mapper.countDeptName(tenantId, name, command.id()) > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "部门名称在租户内已存在：" + name);
        }
        assertParent(tenantId, command.id(), command.parentId());
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("tenantId", tenantId);
        row.put("id", command.id());
        row.put("parentId", command.parentId());
        row.put("name", name);
        row.put("leader", blankToNull(command.leader()));
        row.put("sortNo", command.sortNo() == null ? 0 : command.sortNo());
        row.put("operator", operator);
        mapper.updateDept(row);
        Map<String, Object> after = mapper.findDept(tenantId, command.id());
        audit(tenantId, operator, "ORG_DEPT", "DEPT_EDIT", name, before, after);
        return after;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> changeDeptStatus(Long id, String status, String tenantId,
                                                String operator) {
        Map<String, Object> before = requireDept(id, tenantId);
        String tenant = text(before.get("tenant_id"));
        String normalized = normalizeStatus(status, DEPT_STATUSES, "部门状态");
        long affected = mapper.countUsersByDept(tenant, id);
        mapper.updateDeptStatus(tenant, id, normalized, operator);
        Map<String, Object> after = mapper.findDept(tenant, id);
        Map<String, Object> auditAfter = new LinkedHashMap<>(after);
        auditAfter.put("affected_accounts", affected);
        audit(tenant, operator, "ORG_DEPT", "DEPT_STATUS", text(before.get("name")), before, auditAfter);
        return auditAfter;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> deleteDept(Long id, String tenantId, String operator) {
        Map<String, Object> before = requireDept(id, tenantId);
        String tenant = text(before.get("tenant_id"));
        if (mapper.countChildDepts(tenant, id) > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "部门下仍有子部门，禁止删除；请先迁移或删除子部门");
        }
        long users = mapper.countUsersByDept(tenant, id);
        if (users > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "部门下仍有 " + users + " 个账号，禁止删除；请先调整账号归属");
        }
        mapper.softDeleteDept(tenant, id, operator);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("id", id);
        after.put("deleted", true);
        audit(tenant, operator, "ORG_DEPT", "DEPT_DELETE", text(before.get("name")), before, after);
        return after;
    }

    @Override
    public List<Map<String, Object>> posts(String tenantId, String keyword, String status) {
        return mapper.findPosts(requireTenant(tenantId), blankToNull(keyword), blankToNull(status));
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> createPost(PostCommand command, String operator) {
        Map<String, Object> row = postRow(command, operator);
        String tenant = text(row.get("tenantId"));
        String code = text(row.get("postCode"));
        assertPostCode(code);
        assertPostName(text(row.get("postName")));
        if (mapper.countPostCode(tenant, code, null) > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "岗位编码在租户内已存在：" + code);
        }
        mapper.insertPost(row);
        Long postId = mapper.findPostIdByCode(tenant, code);
        Map<String, Object> saved = mapper.findPost(tenant, postId);
        audit(tenant, operator, "ORG_POST", "POST_CREATE", code, null, saved);
        return saved;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> updatePost(PostCommand command, String operator) {
        if (command == null || command.id() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "岗位 id 必填");
        }
        Map<String, Object> before = requirePost(command.id(), command.tenantId());
        String tenant = text(before.get("tenant_id"));
        String name = trim(command.postName());
        assertPostName(name);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("tenantId", tenant);
        row.put("id", command.id());
        row.put("postName", name);
        row.put("sortNo", command.sortNo() == null ? 0 : command.sortNo());
        row.put("operator", operator);
        mapper.updatePost(row);
        Map<String, Object> after = mapper.findPost(tenant, command.id());
        audit(tenant, operator, "ORG_POST", "POST_EDIT", text(before.get("post_code")), before, after);
        return after;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> changePostStatus(Long id, String status, String tenantId,
                                                String operator) {
        Map<String, Object> before = requirePost(id, tenantId);
        String tenant = text(before.get("tenant_id"));
        String normalized = normalizeStatus(status, DEPT_STATUSES, "岗位状态");
        long affected = mapper.countUsersByPost(tenant, id);
        mapper.updatePostStatus(tenant, id, normalized, operator);
        Map<String, Object> after = mapper.findPost(tenant, id);
        Map<String, Object> auditAfter = new LinkedHashMap<>(after);
        auditAfter.put("affected_accounts", affected);
        audit(tenant, operator, "ORG_POST", "POST_STATUS", text(before.get("post_code")),
                before, auditAfter);
        return auditAfter;
    }

    @Override
    public PageResult<Map<String, Object>> users(UserQuery query) {
        if (query == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String tenant = requireTenant(query.tenantId());
        int page = PageResult.normalizePage(query.page());
        int size = PageResult.normalizePageSize(query.size());
        Map<String, Object> q = new LinkedHashMap<>();
        q.put("tenantId", tenant);
        q.put("deptIds", deptSubtreeIds(tenant, query.deptId()));
        q.put("postId", query.postId());
        q.put("status", blankToNull(query.status()));
        q.put("keyword", blankToNull(query.keyword()));
        q.put("limit", size);
        q.put("offset", (page - 1) * size);
        long total = mapper.countUsers(q);
        List<Map<String, Object>> list = mapper.findUsers(q);
        return PageResult.of(list, total, page * (long) size < total);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> createUser(UserCreateCommand command) {
        if (command == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String tenant = requireTenant(command.tenantId());
        String scope = DataScopePolicy.assertAssignable(command.operatorScope(), command.dataScope());
        String ownerType = blankToNull(command.ownerType());
        if (ownerType == null) {
            // SELF/DEPT 是"在授予者范围内收窄"，主体类型应继承授予者，而不是默认 MCH。
            String basis = DataScopePolicy.SELF.equals(scope) || DataScopePolicy.DEPT.equals(scope)
                    ? command.operatorScope() : scope;
            ownerType = DataScopePolicy.ownerTypeOf(basis);
        }
        assertDeptInTenant(tenant, command.deptId());
        assertPostsInTenant(tenant, command.postIds());
        validateRoles(tenant, command.roleCodes(), command.grantorPermissions());
        AccountLifecycleService.CreatedAccount created = accountLifecycleService.create(
                new AccountLifecycleService.CreateCommand(tenant, ownerType,
                        blankToNull(command.ownerNo()) == null ? tenant : command.ownerNo(),
                        command.loginName(), null, null, command.roleCodes(),
                        command.creatorUserNo(), command.realName(), command.mobile()));
        mapper.updateUserOrg(tenant, created.userNo(), command.deptId(), scope,
                blankToNull(command.realName()), command.creatorUserNo());
        replacePosts(tenant, created.userNo(), command.postIds(), command.creatorUserNo());
        Map<String, Object> saved = mapper.findUser(tenant, created.userNo());
        Map<String, Object> auditAfter = new LinkedHashMap<>(saved);
        auditAfter.put("must_change_password", true);
        audit(tenant, command.creatorUserNo(), "ORG_USER", "USER_CREATE",
                created.userNo(), null, auditAfter);
        return saved;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> updateUser(UserEditCommand command) {
        if (command == null || command.userNo() == null || command.userNo().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "账号必填");
        }
        Map<String, Object> before = requireUser(command.tenantId(), command.userNo());
        String tenant = text(before.get("tenant_id"));
        String currentScope = text(before.get("data_scope"));
        String scope = command.dataScope() == null || command.dataScope().isBlank()
                ? currentScope : DataScopePolicy.assertAssignable(command.operatorScope(),
                command.dataScope());
        assertDeptInTenant(tenant, command.deptId());
        // 手机号不在本入口修改：变更手机号必须走短信验证（§3.11.2），由账号生命周期入口处理。
        accountLifecycleService.edit(new AccountLifecycleService.EditCommand(tenant,
                command.userNo(), null, null, null, null, false, command.operator(),
                command.realName(), null));
        mapper.updateUserOrg(tenant, command.userNo(), command.deptId(), scope,
                blankToNull(command.realName()), command.operator());
        Map<String, Object> after = mapper.findUser(tenant, command.userNo());
        audit(tenant, command.operator(), "ORG_USER", "USER_EDIT", command.userNo(), before, after);
        return after;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> changeUserStatus(UserStatusCommand command) {
        if (command == null || command.userNos() == null || command.userNos().isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "至少选择一个账号");
        }
        String tenant = requireTenant(command.tenantId());
        String status = normalizeStatus(command.status(), USER_STATUSES, "账号状态");
        if ("DISABLED".equals(status) && (command.reason() == null || command.reason().isBlank())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "停用原因必填（§3.11.2）");
        }
        List<String> distinct = distinct(command.userNos());
        List<Map<String, Object>> before = new ArrayList<>();
        for (String userNo : distinct) {
            before.add(requireUser(tenant, userNo));
        }
        for (String userNo : distinct) {
            if ("DISABLED".equals(status)) {
                accountLifecycleService.disable(tenant, userNo, command.reason(), command.operator());
            } else {
                accountLifecycleService.enable(tenant, userNo, command.reason(),
                        command.mobileVerified(), command.reviewer(), command.operator());
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", status);
        result.put("user_nos", distinct);
        result.put("affected_accounts", distinct.size());
        Map<String, Object> auditBefore = new LinkedHashMap<>();
        auditBefore.put("accounts", before);
        audit(tenant, command.operator(), "ORG_USER", "USER_STATUS", String.join(",", distinct),
                auditBefore, result);
        return result;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public ResetResult resetPassword(String tenantId, String userNo, String reason, String operator) {
        requireTenant(tenantId);
        requireUser(tenantId, userNo);
        // 服务层返回的明文只用于下发通道；这里丢弃，不返回响应体（§3.11.2 禁止明文展示）。
        accountLifecycleService.resetPassword(tenantId, userNo, reason, operator);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("user_no", userNo);
        after.put("must_change_password", true);
        after.put("delivered", true);
        audit(tenantId, operator, "ORG_USER", "USER_RESET_PWD", userNo, null, after);
        return new ResetResult(userNo, true, true);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> assignRoles(RoleAssignCommand command) {
        if (command == null || command.userNo() == null || command.userNo().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "账号必填");
        }
        String tenant = requireTenant(command.tenantId());
        requireUser(tenant, command.userNo());
        List<String> roles = distinct(command.roleCodes());
        validateRoles(tenant, roles, command.grantorPermissions());
        List<String> before = mapper.findUserRoleCodes(tenant, command.userNo());
        mapper.deleteUserRoles(tenant, command.userNo());
        List<Map<String, Object>> found = roles.isEmpty()
                ? List.of() : mapper.findRolesByCodes(tenant, roles);
        int index = 0;
        for (Map<String, Object> role : found) {
            mapper.insertUserRole(tenant, command.userNo(),
                    ((Number) role.get("role_id")).longValue(), command.operator(), index == 0);
            index++;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("user_no", command.userNo());
        result.put("role_codes", mapper.findUserRoleCodes(tenant, command.userNo()));
        result.put("affected_accounts", 1);
        Map<String, Object> auditBefore = new LinkedHashMap<>();
        auditBefore.put("role_codes", before);
        audit(tenant, command.operator(), "ORG_USER", "USER_ASSIGN_ROLE", command.userNo(),
                auditBefore, result);
        return result;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> assignPosts(PostAssignCommand command) {
        if (command == null || command.userNo() == null || command.userNo().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "账号必填");
        }
        String tenant = requireTenant(command.tenantId());
        requireUser(tenant, command.userNo());
        assertPostsInTenant(tenant, command.postIds());
        List<Long> before = mapper.findUserPostIds(tenant, command.userNo());
        replacePosts(tenant, command.userNo(), command.postIds(), command.operator());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("user_no", command.userNo());
        result.put("post_ids", mapper.findUserPostIds(tenant, command.userNo()));
        result.put("affected_accounts", 1);
        Map<String, Object> auditBefore = new LinkedHashMap<>();
        auditBefore.put("post_ids", before);
        audit(tenant, command.operator(), "ORG_USER", "USER_ASSIGN_POST", command.userNo(),
                auditBefore, result);
        return result;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> changeDataScope(DataScopeCommand command) {
        if (command == null || command.userNo() == null || command.userNo().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "账号必填");
        }
        String tenant = requireTenant(command.tenantId());
        Map<String, Object> before = requireUser(tenant, command.userNo());
        String scope = DataScopePolicy.assertAssignable(command.operatorScope(),
                command.dataScope());
        mapper.updateUserDataScope(tenant, command.userNo(), scope, command.operator());
        Map<String, Object> after = mapper.findUser(tenant, command.userNo());
        audit(tenant, command.operator(), "ORG_USER", "USER_DATA_SCOPE", command.userNo(),
                before, after);
        return after;
    }

    @Override
    public Map<String, Object> roleDataScope(String tenantId, String roleCode) {
        String tenant = requireTenant(tenantId);
        Map<String, Object> role = requireRole(tenant, roleCode);
        Long roleId = ((Number) role.get("role_id")).longValue();
        Map<String, Object> scope = mapper.findRoleScope(tenant, roleId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("role_code", roleCode);
        result.put("role_name", role.get("role_name"));
        result.put("scope_type", scope == null ? null : scope.get("scope_type"));
        return result;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> saveRoleDataScope(String tenantId, String roleCode, String scopeType,
                                                 String operatorScope, String operator) {
        String tenant = requireTenant(tenantId);
        Map<String, Object> role = requireRole(tenant, roleCode);
        Long roleId = ((Number) role.get("role_id")).longValue();
        Map<String, Object> before = mapper.findRoleScope(tenant, roleId);
        String scope = DataScopePolicy.assertAssignable(operatorScope, scopeType);
        mapper.upsertRoleScope(tenant, roleId, scope, operator, LocalDateTime.now());
        Map<String, Object> after = mapper.findRoleScope(tenant, roleId);
        audit(tenant, operator, "ROLE_SCOPE", "ROLE_DATA_SCOPE", roleCode, before, after);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("role_code", roleCode);
        result.put("scope_type", scope);
        return result;
    }

    // ---------------- helpers ----------------

    private Map<String, Object> deptRow(DeptCommand command, String operator) {
        if (command == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String tenant = requireTenant(command.tenantId());
        String name = trim(command.name());
        assertDeptName(name);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("tenantId", tenant);
        row.put("parentId", command.parentId());
        row.put("name", name);
        row.put("leader", blankToNull(command.leader()));
        row.put("sortNo", command.sortNo() == null ? 0 : command.sortNo());
        row.put("status", command.status() == null ? "ACTIVE"
                : normalizeStatus(command.status(), DEPT_STATUSES, "部门状态"));
        row.put("operator", operator == null ? "system" : operator);
        return row;
    }

    private Map<String, Object> postRow(PostCommand command, String operator) {
        if (command == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String tenant = requireTenant(command.tenantId());
        String code = trim(command.postCode());
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("tenantId", tenant);
        row.put("postCode", code);
        row.put("postName", trim(command.postName()));
        row.put("sortNo", command.sortNo() == null ? 0 : command.sortNo());
        row.put("status", command.status() == null ? "ACTIVE"
                : normalizeStatus(command.status(), DEPT_STATUSES, "岗位状态"));
        row.put("operator", operator == null ? "system" : operator);
        return row;
    }

    private Map<String, Object> requireDept(Long id, String tenantId) {
        String tenant = requireTenant(tenantId);
        Map<String, Object> dept = id == null ? null : mapper.findDept(tenant, id);
        if (dept == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "部门不存在或不属于本租户");
        }
        return dept;
    }

    private Map<String, Object> requirePost(Long id, String tenantId) {
        String tenant = requireTenant(tenantId);
        Map<String, Object> post = id == null ? null : mapper.findPost(tenant, id);
        if (post == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "岗位不存在或不属于本租户");
        }
        return post;
    }

    private Map<String, Object> requireUser(String tenantId, String userNo) {
        String tenant = requireTenant(tenantId);
        Map<String, Object> user = userNo == null ? null : mapper.findUser(tenant, userNo);
        if (user == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "账号不存在或不属于本租户");
        }
        return user;
    }

    private Map<String, Object> requireRole(String tenantId, String roleCode) {
        if (roleCode == null || roleCode.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "角色编码必填");
        }
        Map<String, Object> role = mapper.findRoleByCode(tenantId, roleCode);
        if (role == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "角色不存在或不属于本租户");
        }
        return role;
    }

    private void assertParent(String tenantId, Long selfId, Long parentId) {
        if (parentId == null) {
            return;
        }
        if (parentId.equals(selfId)) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "父部门不能是自身");
        }
        Map<String, Object> parent = mapper.findDept(tenantId, parentId);
        if (parent == null) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "父部门不存在或不属于本租户");
        }
        if (selfId == null) {
            return;
        }
        // 防止把部门挂到自己的后代下形成环。
        Map<Long, Long> parentOf = new LinkedHashMap<>();
        for (Map<String, Object> row : mapper.findDepts(tenantId)) {
            Object id = row.get("id");
            Object parentValue = row.get("parent_id");
            if (id instanceof Number idNumber) {
                parentOf.put(idNumber.longValue(),
                        parentValue instanceof Number p ? p.longValue() : null);
            }
        }
        Long cursor = parentId;
        Set<Long> seen = new LinkedHashSet<>();
        while (cursor != null && seen.add(cursor)) {
            if (cursor.equals(selfId)) {
                throw new BizException(CommonErrorCode.PARAM_INVALID,
                        "父部门不能是当前部门的后代，否则形成环");
            }
            cursor = parentOf.get(cursor);
        }
    }

    private void assertDeptInTenant(String tenantId, Long deptId) {
        if (deptId != null && mapper.findDept(tenantId, deptId) == null) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "部门不存在或不属于本租户");
        }
    }

    private void assertPostsInTenant(String tenantId, List<Long> postIds) {
        if (postIds == null || postIds.isEmpty()) {
            return;
        }
        for (Long postId : distinctObjects(postIds)) {
            if (postId == null || mapper.findPost(tenantId, postId) == null) {
                throw new BizException(CommonErrorCode.PARAM_INVALID, "岗位不存在或不属于本租户");
            }
        }
    }

    private void validateRoles(String tenantId, List<String> roleCodes,
                               List<String> grantorPermissions) {
        List<String> roles = distinct(roleCodes);
        if (roles.isEmpty()) {
            return;
        }
        List<Map<String, Object>> found = mapper.findRolesByCodes(tenantId, roles);
        if (found.size() != roles.size()) {
            Set<String> foundCodes = new LinkedHashSet<>();
            for (Map<String, Object> role : found) {
                foundCodes.add(text(role.get("role_code")));
            }
            List<String> missing = roles.stream().filter(code -> !foundCodes.contains(code)).toList();
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "角色不存在或不属于本租户：" + String.join(",", missing));
        }
        for (Map<String, Object> role : found) {
            if (!"ACTIVE".equals(text(role.get("status")))) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "已停用角色不可分配：" + text(role.get("role_code")));
            }
        }
        List<String> permissions = mapper.findRolePermissionsByCodes(tenantId, roles);
        Set<String> grantor = grantorPermissions == null ? Set.of()
                : new LinkedHashSet<>(grantorPermissions);
        List<String> overreach = permissions.stream()
                .filter(code -> !grantor.contains(code)).toList();
        if (!overreach.isEmpty()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "越权授予：角色权限不在操作者子集内：" + String.join(",", overreach));
        }
        PermissionExclusivity.assertNoConflict(permissions);
    }

    private void replacePosts(String tenantId, String userNo, List<Long> postIds, String operator) {
        mapper.deleteUserPosts(tenantId, userNo);
        for (Long postId : distinctObjects(postIds)) {
            if (postId != null) {
                mapper.insertUserPost(tenantId, userNo, postId, operator);
            }
        }
    }

    private List<Long> deptSubtreeIds(String tenantId, Long deptId) {
        if (deptId == null) {
            return null;
        }
        List<Map<String, Object>> rows = mapper.findDepts(tenantId);
        Map<Long, List<Long>> children = new LinkedHashMap<>();
        boolean exists = false;
        for (Map<String, Object> row : rows) {
            Object idValue = row.get("id");
            Object parentValue = row.get("parent_id");
            if (!(idValue instanceof Number idNumber)) {
                continue;
            }
            Long id = idNumber.longValue();
            if (id.equals(deptId)) {
                exists = true;
            }
            Long parent = parentValue instanceof Number p ? p.longValue() : null;
            if (parent != null) {
                children.computeIfAbsent(parent, key -> new ArrayList<>()).add(id);
            }
        }
        if (!exists) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "部门不存在或不属于本租户");
        }
        List<Long> result = new ArrayList<>();
        collectDept(deptId, children, result);
        return result;
    }

    private static void collectDept(Long id, Map<Long, List<Long>> children, List<Long> out) {
        out.add(id);
        for (Long child : children.getOrDefault(id, List.of())) {
            if (!out.contains(child)) {
                collectDept(child, children, out);
            }
        }
    }

    private static void assertDeptName(String name) {
        if (name == null || name.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "部门名称必填");
        }
        if (name.length() > 64) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "部门名称不能超过 64 字符");
        }
    }

    private static void assertPostCode(String code) {
        if (code == null || !code.matches("^[A-Za-z][A-Za-z0-9_-]{1,63}$")) {
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "岗位编码必须为字母开头，字母/数字/下划线/短横线（2-64 位）");
        }
    }

    private static void assertPostName(String name) {
        if (name == null || name.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "岗位名称必填");
        }
        if (name.length() > 64) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "岗位名称不能超过 64 字符");
        }
    }

    private static String normalizeStatus(String status, Set<String> allowed, String label) {
        String normalized = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    label + "只能是 " + String.join("/", allowed));
        }
        return normalized;
    }

    private static String requireTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "取不到租户，拒绝访问");
        }
        return tenantId.trim();
    }

    private static List<String> distinct(List<String> values) {
        if (values == null) {
            return List.of();
        }
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                result.add(value.trim());
            }
        }
        return new ArrayList<>(result);
    }

    private static List<Long> distinctObjects(List<Long> values) {
        if (values == null) {
            return List.of();
        }
        LinkedHashSet<Long> result = new LinkedHashSet<>();
        for (Long value : values) {
            if (value != null) {
                result.add(value);
            }
        }
        return new ArrayList<>(result);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private void audit(String tenantId, String operator, String module, String action,
                       String targetRef, Object before, Object after) {
        LogWriteApi api = logWriteApiProvider == null ? null : logWriteApiProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        try {
            api.appendOpLog(new LogWriteApi.OpLogEntry(
                    tenantId == null || tenantId.isBlank() ? "0" : tenantId,
                    operator == null ? "system" : operator, module, action, targetRef,
                    before == null ? null : json(before), json(after),
                    TraceContext.traceId()));
        } catch (Exception ignored) {
            // 审计写失败不得阻断组织配置主链路；失败由治理域内部记录。
        }
    }

    private static String json(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String text) {
            return text;
        }
        try {
            return JSON.writeValueAsString(value);
        } catch (Exception e) {
            return String.valueOf(value);
        }
    }

}
