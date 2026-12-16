package com.pay.milipay.identity.controller.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.identity.service.OrgService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 组织架构 / 岗位 / 人员分配入口（§3.9、§3.11、§5.6.3、§18.1）。
 *
 * <p>租户隔离：平台域可指定 tenant_id（缺省 0=平台），租户域强制取令牌租户并忽略入参；
 * 所有查询/写入都带 tenant_id 谓词。权限码一码一接口。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class OrgAdminController {

    private final OrgService service;

    public OrgAdminController(OrgService service) {
        this.service = service;
    }

    public record DeptRequest(
            @JsonProperty("id") Long id,
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("parent_id") Long parentId,
            @JsonProperty("name") String name,
            @JsonProperty("leader") String leader,
            @JsonProperty("sort_no") Integer sortNo,
            @JsonProperty("status") String status) {
    }

    public record PostRequest(
            @JsonProperty("id") Long id,
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("post_code") String postCode,
            @JsonProperty("post_name") String postName,
            @JsonProperty("sort_no") Integer sortNo,
            @JsonProperty("status") String status) {
    }

    public record OrgStatusRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("id") Long id,
            @JsonProperty("status") String status) {
    }

    public record UserCreateRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("owner_type") String ownerType,
            @JsonProperty("owner_no") String ownerNo,
            @JsonProperty("login_name") String loginName,
            @JsonProperty("real_name") String realName,
            /** 明文手机号；服务端哈希+掩码，不落库、不回显。 */
            @JsonProperty("mobile") String mobile,
            @JsonProperty("dept_id") Long deptId,
            @JsonProperty("post_ids") List<Long> postIds,
            @JsonProperty("role_codes") List<String> roleCodes,
            @JsonProperty("data_scope") String dataScope,
            @JsonProperty("creator_user_no") String creatorUserNo) {
    }

    public record UserEditRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("user_no") String userNo,
            @JsonProperty("real_name") String realName,
            @JsonProperty("dept_id") Long deptId,
            @JsonProperty("data_scope") String dataScope) {
    }

    public record UserStatusRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("user_nos") List<String> userNos,
            @JsonProperty("status") String status,
            @JsonProperty("reason") String reason,
            @JsonProperty("mobile_verified") boolean mobileVerified,
            @JsonProperty("reviewer") String reviewer) {
    }

    public record ResetPasswordRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("user_no") String userNo,
            @JsonProperty("reason") String reason) {
    }

    public record RoleAssignRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("user_no") String userNo,
            @JsonProperty("role_codes") List<String> roleCodes) {
    }

    public record PostAssignRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("user_no") String userNo,
            @JsonProperty("post_ids") List<Long> postIds) {
    }

    public record DataScopeRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("user_no") String userNo,
            @JsonProperty("data_scope") String dataScope) {
    }

    public record RoleDataScopeRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("role_code") String roleCode,
            @JsonProperty("scope_type") String scopeType) {
    }

    @GetMapping("/v1/admin/org/depts/tree")
    @RequirePermission(PermissionCodes.SYS_DEPT_READ)
    public Result<List<Map<String, Object>>> deptTree(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        return ok(service.deptTree(tenant(tenantId)));
    }

    @PostMapping("/v1/admin/org/depts/create")
    @RequirePermission(PermissionCodes.SYS_DEPT_CREATE)
    public Result<Map<String, Object>> createDept(@RequestBody DeptRequest request) {
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.createDept(new OrgService.DeptCommand(null, tenant(request.tenantId()),
                request.parentId(), request.name(), request.leader(), request.sortNo(),
                request.status()), operator()));
    }

    @PostMapping("/v1/admin/org/depts/update")
    @RequirePermission(PermissionCodes.SYS_DEPT_EDIT)
    public Result<Map<String, Object>> updateDept(@RequestBody DeptRequest request) {
        if (request == null || request.id() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.updateDept(new OrgService.DeptCommand(request.id(),
                tenant(request.tenantId()), request.parentId(), request.name(), request.leader(),
                request.sortNo(), request.status()), operator()));
    }

    @PostMapping("/v1/admin/org/depts/status")
    @RequirePermission(PermissionCodes.SYS_DEPT_STATUS)
    public Result<Map<String, Object>> deptStatus(@RequestBody OrgStatusRequest request) {
        if (request == null || request.id() == null || request.status() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.changeDeptStatus(request.id(), request.status(),
                tenant(request.tenantId()), operator()));
    }

    @PostMapping("/v1/admin/org/depts/delete")
    @RequirePermission(PermissionCodes.SYS_DEPT_DELETE)
    public Result<Map<String, Object>> deleteDept(@RequestBody OrgStatusRequest request) {
        if (request == null || request.id() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.deleteDept(request.id(), tenant(request.tenantId()), operator()));
    }

    @GetMapping("/v1/admin/org/posts")
    @RequirePermission(PermissionCodes.SYS_POST_READ)
    public Result<List<Map<String, Object>>> posts(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "status", required = false) String status) {
        return ok(service.posts(tenant(tenantId), keyword, status));
    }

    @PostMapping("/v1/admin/org/posts/create")
    @RequirePermission(PermissionCodes.SYS_POST_CREATE)
    public Result<Map<String, Object>> createPost(@RequestBody PostRequest request) {
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.createPost(new OrgService.PostCommand(null, tenant(request.tenantId()),
                request.postCode(), request.postName(), request.sortNo(), request.status()),
                operator()));
    }

    @PostMapping("/v1/admin/org/posts/update")
    @RequirePermission(PermissionCodes.SYS_POST_EDIT)
    public Result<Map<String, Object>> updatePost(@RequestBody PostRequest request) {
        if (request == null || request.id() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.updatePost(new OrgService.PostCommand(request.id(),
                tenant(request.tenantId()), request.postCode(), request.postName(),
                request.sortNo(), request.status()), operator()));
    }

    @PostMapping("/v1/admin/org/posts/status")
    @RequirePermission(PermissionCodes.SYS_POST_STATUS)
    public Result<Map<String, Object>> postStatus(@RequestBody OrgStatusRequest request) {
        if (request == null || request.id() == null || request.status() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.changePostStatus(request.id(), request.status(),
                tenant(request.tenantId()), operator()));
    }

    @GetMapping("/v1/admin/org/users")
    @RequirePermission(PermissionCodes.SYS_USER_READ)
    public Result<PageResult<Map<String, Object>>> users(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "dept_id", required = false) Long deptId,
            @RequestParam(name = "post_id", required = false) Long postId,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        return ok(service.users(new OrgService.UserQuery(tenant(tenantId), deptId, postId,
                status, keyword, page, pageSize)));
    }

    @PostMapping("/v1/admin/org/users/create")
    @RequirePermission(PermissionCodes.SYS_USER_CREATE)
    public Result<Map<String, Object>> createUser(@RequestBody UserCreateRequest request) {
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        TokenClaims claims = claims();
        return ok(service.createUser(new OrgService.UserCreateCommand(
                tenant(request.tenantId()), request.ownerType(), request.ownerNo(),
                request.loginName(), request.realName(), request.mobile(), request.deptId(),
                request.postIds(), request.roleCodes(), request.dataScope(),
                claims.dataScope().name(), claims.permissions(),
                request.creatorUserNo() == null ? operator() : request.creatorUserNo())));
    }

    @PostMapping("/v1/admin/org/users/update")
    @RequirePermission(PermissionCodes.SYS_USER_EDIT)
    public Result<Map<String, Object>> updateUser(@RequestBody UserEditRequest request) {
        if (request == null || request.userNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        TokenClaims claims = claims();
        // 编辑接口只改姓名/部门；数据域是独立权限，缺少 sys.user.datascope 时忽略入参。
        String dataScope = claims.permissions() != null
                && claims.permissions().contains(PermissionCodes.SYS_USER_DATA_SCOPE)
                ? request.dataScope() : null;
        return ok(service.updateUser(new OrgService.UserEditCommand(tenant(request.tenantId()),
                request.userNo(), request.realName(), request.deptId(), dataScope,
                claims.dataScope().name(), operator())));
    }

    @PostMapping("/v1/admin/org/users/status")
    @RequirePermission(PermissionCodes.SYS_USER_STATUS)
    public Result<Map<String, Object>> userStatus(@RequestBody UserStatusRequest request) {
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.changeUserStatus(new OrgService.UserStatusCommand(
                tenant(request.tenantId()), request.userNos(), request.status(), request.reason(),
                request.mobileVerified(), request.reviewer(), operator())));
    }

    @PostMapping("/v1/admin/org/users/reset-password")
    @RequirePermission(PermissionCodes.SYS_USER_RESET_PWD)
    public Result<OrgService.ResetResult> resetPassword(@RequestBody ResetPasswordRequest request) {
        if (request == null || request.userNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.resetPassword(tenant(request.tenantId()), request.userNo(),
                request.reason(), operator()));
    }

    @PostMapping("/v1/admin/org/users/roles")
    @RequirePermission(PermissionCodes.SYS_USER_ASSIGN_ROLE)
    public Result<Map<String, Object>> assignRoles(@RequestBody RoleAssignRequest request) {
        if (request == null || request.userNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        TokenClaims claims = claims();
        return ok(service.assignRoles(new OrgService.RoleAssignCommand(tenant(request.tenantId()),
                request.userNo(), request.roleCodes(), claims.permissions(), operator())));
    }

    @PostMapping("/v1/admin/org/users/posts")
    @RequirePermission(PermissionCodes.SYS_USER_ASSIGN_POST)
    public Result<Map<String, Object>> assignPosts(@RequestBody PostAssignRequest request) {
        if (request == null || request.userNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.assignPosts(new OrgService.PostAssignCommand(tenant(request.tenantId()),
                request.userNo(), request.postIds(), operator())));
    }

    @PostMapping("/v1/admin/org/users/data-scope")
    @RequirePermission(PermissionCodes.SYS_USER_DATA_SCOPE)
    public Result<Map<String, Object>> dataScope(@RequestBody DataScopeRequest request) {
        if (request == null || request.userNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        TokenClaims claims = claims();
        return ok(service.changeDataScope(new OrgService.DataScopeCommand(
                tenant(request.tenantId()), request.userNo(), request.dataScope(),
                claims.dataScope().name(), operator())));
    }

    @GetMapping("/v1/admin/govern/roles/data-scope")
    @RequirePermission(PermissionCodes.SYS_ROLE_DATA_SCOPE_READ)
    public Result<Map<String, Object>> roleDataScope(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "role_code") String roleCode) {
        return ok(service.roleDataScope(tenant(tenantId), roleCode));
    }

    @PostMapping("/v1/admin/govern/roles/data-scope")
    @RequirePermission(PermissionCodes.SYS_ROLE_DATA_SCOPE)
    public Result<Map<String, Object>> saveRoleDataScope(@RequestBody RoleDataScopeRequest request) {
        if (request == null || request.roleCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        TokenClaims claims = claims();
        return ok(service.saveRoleDataScope(tenant(request.tenantId()), request.roleCode(),
                request.scopeType(), claims.dataScope().name(), operator()));
    }

    /** 平台域可指定 tenant_id（缺省 0=平台）；租户域强制取令牌租户，忽略入参。 */
    private static String tenant(String requested) {
        TokenClaims claims = claims();
        if (claims.dataScope() == DataScope.PLATFORM) {
            return requested == null || requested.isBlank() ? "0" : requested.trim();
        }
        return claims.tenantId();
    }

    private static TokenClaims claims() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }

    private static String operator() {
        TokenClaims claims = SecurityContext.claims();
        return claims == null ? "system" : String.valueOf(claims.accountId());
    }

    private static <T> Result<T> ok(T data) {
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }
}
