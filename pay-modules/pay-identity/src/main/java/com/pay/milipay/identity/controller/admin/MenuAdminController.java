package com.pay.milipay.identity.controller.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.identity.service.MenuConfigService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台治理「菜单配置」写入口（§3.9、§3.11.4、§15.3）。
 *
 * <p>平台模板 tenant_id=0，只有平台账号可读可改；租户只能对本租户角色做菜单授权，
 * 入参 tenant_id 在租户域一律忽略，以令牌为准。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class MenuAdminController {

    private final MenuConfigService service;

    public MenuAdminController(MenuConfigService service) {
        this.service = service;
    }

    public record MenuUpsertRequest(
            @JsonProperty("menu_code") String menuCode,
            @JsonProperty("parent_code") String parentCode,
            @JsonProperty("menu_type") String menuType,
            @JsonProperty("title") String title,
            @JsonProperty("path") String path,
            @JsonProperty("component") String component,
            @JsonProperty("icon") String icon,
            @JsonProperty("sort_no") Integer sortNo,
            @JsonProperty("end") String end,
            @JsonProperty("permission_code") String permissionCode,
            @JsonProperty("visible") Boolean visible,
            @JsonProperty("keep_alive") Boolean keepAlive,
            @JsonProperty("external_link") String externalLink) {
    }

    public record MenuStatusRequest(
            @JsonProperty("menu_code") String menuCode,
            @JsonProperty("status") String status) {
    }

    public record MenuSortRequest(@JsonProperty("items") List<MenuSortItem> items) {
    }

    public record MenuDeleteRequest(@JsonProperty("menu_code") String menuCode) {
    }

    public record MenuSortItem(
            @JsonProperty("menu_code") String menuCode,
            @JsonProperty("sort_no") Integer sortNo) {
    }

    public record RoleMenuRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("menu_codes") List<String> menuCodes) {
    }

    @GetMapping("/v1/admin/govern/menus")
    @RequirePermission(PermissionCodes.SYS_MENU_READ)
    public Result<List<Map<String, Object>>> tree(
            @RequestParam(name = "end", required = false) String end) {
        requirePlatform();
        return ok(service.tree(end));
    }

    /** 新建：menu_code 创建后不可改。 */
    @PostMapping("/v1/admin/govern/menus")
    @RequirePermission(PermissionCodes.SYS_MENU_CREATE)
    public Result<Map<String, Object>> create(@RequestBody MenuUpsertRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.create(command(request), operator()));
    }

    @PostMapping("/v1/admin/govern/menus/edit")
    @RequirePermission(PermissionCodes.SYS_MENU_EDIT)
    public Result<Map<String, Object>> edit(@RequestBody MenuUpsertRequest request) {
        requirePlatform();
        if (request == null || request.menuCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.edit(command(request), operator()));
    }

    /** 启停。 */
    @PostMapping("/v1/admin/govern/menus/status")
    @RequirePermission(PermissionCodes.SYS_MENU_STATUS)
    public Result<Map<String, Object>> status(@RequestBody MenuStatusRequest request) {
        requirePlatform();
        if (request == null || request.menuCode() == null || request.status() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.changeStatus(request.menuCode(), request.status(), operator()));
    }

    /** 删除菜单：存在子菜单时拒绝；同步清理角色授权。 */
    @PostMapping("/v1/admin/govern/menus/delete")
    @RequirePermission(PermissionCodes.SYS_MENU_DELETE)
    public Result<Map<String, Object>> deleteMenu(@RequestBody MenuDeleteRequest request) {
        requirePlatform();
        if (request == null || request.menuCode() == null || request.menuCode().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.deleteMenu(request.menuCode(), operator()));
    }

    @PostMapping("/v1/admin/govern/menus/sort")
    @RequirePermission(PermissionCodes.SYS_MENU_SORT)
    public Result<Void> sort(@RequestBody MenuSortRequest request) {
        requirePlatform();
        if (request == null || request.items() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        service.sort(request.items().stream()
                .map(item -> new MenuConfigService.MenuSortItem(item.menuCode(), item.sortNo()))
                .toList(), operator());
        return ok(null);
    }

    @GetMapping("/v1/admin/govern/roles/{roleCode}/menus")
    @RequirePermission(PermissionCodes.SYS_MENU_ROLE_READ)
    public Result<List<String>> roleMenus(
            @PathVariable("roleCode") String roleCode,
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        return ok(service.roleMenus(resolveTenant(tenantId), roleCode));
    }

    @PostMapping("/v1/admin/govern/roles/{roleCode}/menus")
    @RequirePermission(PermissionCodes.SYS_MENU_GRANT)
    public Result<Map<String, Object>> grant(
            @PathVariable("roleCode") String roleCode,
            @RequestBody RoleMenuRequest request) {
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return ok(service.saveRoleMenus(resolveTenant(request.tenantId()), roleCode,
                request.menuCodes(), claims.permissions(), operator()));
    }

    private static MenuConfigService.MenuCommand command(MenuUpsertRequest request) {
        return new MenuConfigService.MenuCommand(request.menuCode(), request.parentCode(),
                request.menuType(), request.title(), request.path(), request.component(),
                request.icon(), request.sortNo(), request.end(), request.permissionCode(),
                request.visible(), request.keepAlive(), request.externalLink());
    }

    /** 平台模板只允许平台账号读写；租户域请求一律 403。 */
    private static void requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "仅平台账号可维护菜单定义");
        }
    }

    /** 平台域可指定 tenant_id；租户域强制取令牌租户，忽略入参（§3.13.2）。 */
    private static String resolveTenant(String requested) {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        if (claims.dataScope() == DataScope.PLATFORM) {
            if (requested == null || requested.isBlank()) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "平台操作需指定 tenant_id");
            }
            return requested;
        }
        return claims.tenantId();
    }

    private static String operator() {
        TokenClaims claims = SecurityContext.claims();
        return claims == null ? "system" : String.valueOf(claims.accountId());
    }

    private static <T> Result<T> ok(T data) {
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }
}
