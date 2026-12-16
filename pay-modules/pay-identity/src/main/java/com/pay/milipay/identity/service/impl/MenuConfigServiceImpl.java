package com.pay.milipay.identity.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.govern.LogWriteApi;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.identity.domain.MenuTreeBuilder;
import com.pay.milipay.identity.domain.PermissionExclusivity;
import com.pay.milipay.identity.mapper.MenuConfigMapper;
import com.pay.milipay.identity.service.MenuConfigService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 菜单配置实现（§3.9 权限模型 / §3.11.4 权限分配 / §15.3 配置中心）。
 *
 * <p>三道防线同时成立才算一次合法授权：</p>
 * <ol>
 *   <li>菜单必须属于本租户或平台模板（跨租户不可见）；</li>
 *   <li>菜单权限码必须是授予者权限集合的子集（不能越权下放）；</li>
 *   <li>授权后的权限集合不得命中互斥（提交/复核、成本/路由、密钥/其他）。</li>
 * </ol>
 */
@Service
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class MenuConfigServiceImpl implements MenuConfigService {

    private static final Set<String> ENDS = Set.of("op", "sp", "mch", "dm", "cs");
    private static final Set<String> STATUSES = Set.of("ACTIVE", "DISABLED");
    private static final ObjectMapper JSON = new ObjectMapper();

    private final MenuConfigMapper mapper;

    /** op_log 由治理域实现；未装配/写失败不得阻断菜单配置主链路。 */
    @Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<LogWriteApi> logWriteApiProvider;

    public MenuConfigServiceImpl(MenuConfigMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<Map<String, Object>> tree(String end) {
        String normalized = end == null ? null : normalizeEnd(end);
        return MenuTreeBuilder.build(mapper.findMenus("0", normalized));
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> create(MenuCommand command, String operator) {
        requireCommand(command);
        String menuCode = command.menuCode().trim();
        if (!menuCode.matches("^[a-z][a-z0-9._-]{2,63}$")) {
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "菜单编码必须为小写字母/数字/点/下划线/短横线（3-64 位）");
        }
        if (mapper.findMenu("0", menuCode) != null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "菜单编码已存在，请使用编辑接口（menu_code 创建后不可改）");
        }
        String end = normalizeEnd(command.end());
        assertParent(menuCode, command.parentCode(), end);
        String menuType = normalizeMenuType(command.menuType());
        String permissionCode = normalizePermission(command.permissionCode());
        assertButtonPermission(menuType, permissionCode);
        Map<String, Object> menu = menuRow(menuCode, command.parentCode(), menuType,
                command.title(), command.path(), command.component(), command.icon(),
                sortNo(command.sortNo()), end, permissionCode,
                command.visible() == null || command.visible(),
                command.keepAlive() != null && command.keepAlive(),
                normalizeExternalLink(command.externalLink()), operator);
        mapper.insertMenu(menu);
        Map<String, Object> saved = mapper.findMenu("0", menuCode);
        audit("0", operator, "menu", "MENU_CREATE", menuCode, null, saved);
        return saved;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> edit(MenuCommand command, String operator) {
        requireCommand(command);
        String menuCode = command.menuCode().trim();
        Map<String, Object> before = requireMenu(menuCode);
        String end = normalizeEnd(text(before.get("end")));
        String parentCode = command.parentCode() == null
                ? textOrNull(before.get("parent_code")) : command.parentCode().trim();
        assertParent(menuCode, parentCode, end);
        String menuType = command.menuType() == null || command.menuType().isBlank()
                ? textOrDefault(before.get("menu_type"), "MENU")
                : normalizeMenuType(command.menuType());
        String permissionCode = normalizePermission(command.permissionCode());
        assertButtonPermission(menuType, permissionCode);
        Map<String, Object> menu = menuRow(menuCode, parentCode, menuType, command.title(),
                command.path(), command.component(), command.icon(),
                command.sortNo() == null ? number(before.get("sort_no")) : command.sortNo(),
                end, permissionCode,
                command.visible() == null ? flag(before.get("visible")) : command.visible(),
                command.keepAlive() == null ? flag(before.get("keep_alive")) : command.keepAlive(),
                normalizeExternalLink(command.externalLink()), operator);
        mapper.updateMenu(menu);
        Map<String, Object> after = mapper.findMenu("0", menuCode);
        audit("0", operator, "menu", "MENU_EDIT", menuCode, before, after);
        return after;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> changeStatus(String menuCode, String status, String operator) {
        String normalized = normalizeStatus(status);
        Map<String, Object> before = requireMenu(menuCode);
        String current = text(before.get("status"));
        if (normalized.equals(current)) {
            return before;
        }
        mapper.updateMenuStatus("0", menuCode, normalized, operator);
        Map<String, Object> after = mapper.findMenu("0", menuCode);
        long affectedRoles = mapper.countRolesByMenu("0", menuCode);
        audit("0", operator, "menu", "MENU_STATUS", menuCode, before, after);
        return after;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> deleteMenu(String menuCode, String operator) {
        if (menuCode == null || menuCode.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "菜单编码必填");
        }
        String code = menuCode.trim();
        Map<String, Object> before = requireMenu(code);
        String end = normalizeEnd(text(before.get("end")));
        List<Map<String, Object>> rows = mapper.findMenus("0", end);
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                if (code.equals(text(row.get("parent_code")))) {
                    throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                            "存在子菜单，请先删除子菜单");
                }
            }
        }
        long affectedRoles = mapper.countRolesByMenu("0", code);
        mapper.deleteRoleMenuGrants(code);
        mapper.deleteMenu("0", code);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("menu_code", code);
        result.put("deleted", true);
        result.put("affected_roles", affectedRoles);
        audit("0", operator, "menu", "MENU_DELETE", code, before, result);
        return result;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public void sort(List<MenuSortItem> items, String operator) {
        if (items == null || items.isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "排序项不能为空");
        }
        List<String> codes = new ArrayList<>();
        Map<String, Object> before = new LinkedHashMap<>();
        List<Map<String, Object>> beforeItems = new ArrayList<>();
        for (MenuSortItem item : items) {
            if (item == null || item.menuCode() == null || item.menuCode().isBlank()
                    || item.sortNo() == null) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "排序项需包含 menu_code 与 sort_no");
            }
            if (item.sortNo() < 0) {
                throw new BizException(CommonErrorCode.PARAM_INVALID, "sort_no 不能为负数");
            }
            Map<String, Object> existing = requireMenu(item.menuCode().trim());
            codes.add(item.menuCode().trim());
            Map<String, Object> beforeItem = new LinkedHashMap<>();
            beforeItem.put("menu_code", item.menuCode().trim());
            beforeItem.put("sort_no", number(existing.get("sort_no")));
            beforeItems.add(beforeItem);
        }
        before.put("items", beforeItems);
        for (MenuSortItem item : items) {
            mapper.updateMenuSort("0", item.menuCode().trim(), item.sortNo(), operator);
        }
        long affectedRoles = mapper.countRolesByMenus("0", codes);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("menu_codes", codes);
        after.put("affected_roles", affectedRoles);
        audit("0", operator, "menu", "MENU_SORT", String.join(",", codes), before, after);
    }

    @Override
    public List<String> roleMenus(String tenantId, String roleCode) {
        requireTenant(tenantId);
        requireRole(tenantId, roleCode);
        return mapper.findRoleMenuCodes(tenantId, roleCode);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> saveRoleMenus(String tenantId, String roleCode, List<String> menuCodes,
                                             List<String> grantorPermissions, String operator) {
        requireTenant(tenantId);
        Map<String, Object> role = requireRole(tenantId, roleCode);
        Long roleId = ((Number) role.get("roleId")).longValue();
        List<String> requested = distinct(menuCodes);

        List<Map<String, Object>> grantable = requested.isEmpty()
                ? List.of() : mapper.findGrantableMenus(tenantId, requested);
        if (grantable.size() != requested.size()) {
            Set<String> found = new LinkedHashSet<>();
            for (Map<String, Object> row : grantable) {
                found.add(text(row.get("menu_code")));
            }
            List<String> missing = requested.stream().filter(code -> !found.contains(code)).toList();
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "菜单不存在或不属于本租户/平台模板：" + String.join(",", missing));
        }
        for (Map<String, Object> row : grantable) {
            if (!"ACTIVE".equals(text(row.get("status")))) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "已停用菜单不可授权：" + text(row.get("menu_code")));
            }
        }

        List<String> permissionCodes = new ArrayList<>();
        for (Map<String, Object> row : grantable) {
            String perm = textOrNull(row.get("permission_code"));
            if (perm != null) {
                permissionCodes.add(perm);
            }
        }
        Set<String> grantor = grantorPermissions == null
                ? Set.of() : new LinkedHashSet<>(grantorPermissions);
        List<String> overreach = permissionCodes.stream().filter(code -> !grantor.contains(code)).toList();
        if (!overreach.isEmpty()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "越权授予：以下权限码不在授予者权限子集内：" + String.join(",", overreach));
        }
        PermissionExclusivity.assertNoConflict(permissionCodes);

        List<String> before = mapper.findRoleMenuCodes(tenantId, roleCode);
        mapper.deleteRoleMenus(tenantId, roleId);
        for (String menuCode : requested) {
            mapper.insertRoleMenu(tenantId, roleId, menuCode, operator);
        }
        List<String> after = mapper.findRoleMenuCodes(tenantId, roleCode);
        Map<String, Object> auditAfter = new LinkedHashMap<>();
        auditAfter.put("menu_codes", after);
        auditAfter.put("permission_codes", permissionCodes);
        auditAfter.put("affected_roles", 1);
        Map<String, Object> auditBefore = new LinkedHashMap<>();
        auditBefore.put("menu_codes", before);
        audit(tenantId, operator, "role_menu", "ROLE_MENU_GRANT", roleCode, auditBefore, auditAfter);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("role_code", roleCode);
        result.put("menu_codes", after);
        result.put("affected_roles", 1);
        return result;
    }

    @Override
    public List<Map<String, Object>> effectiveTree(String tenantId, List<String> roleCodes,
                                                   List<String> permissionCodes) {
        requireTenant(tenantId);
        if (roleCodes == null || roleCodes.isEmpty()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "取不到当前账号角色，拒绝返回空菜单");
        }
        List<String> permissions = permissionCodes == null ? List.of() : permissionCodes;
        List<Map<String, Object>> rows = mapper.findEffectiveMenus(tenantId, roleCodes, permissions);
        Set<String> allowed = new LinkedHashSet<>(permissions);
        List<Map<String, Object>> visible = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            if (!"ACTIVE".equals(text(row.get("status"))) || !flag(row.get("visible"))) {
                continue;
            }
            String perm = textOrNull(row.get("permission_code"));
            if (perm == null || allowed.contains(perm)) {
                visible.add(row);
            }
        }
        return MenuTreeBuilder.buildVisible(visible);
    }

    private Map<String, Object> requireMenu(String menuCode) {
        String code = menuCode == null ? "" : menuCode.trim();
        Map<String, Object> menu = code.isBlank() ? null : mapper.findMenu("0", code);
        if (menu == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "菜单不存在: " + menuCode);
        }
        return menu;
    }

    private Map<String, Object> requireRole(String tenantId, String roleCode) {
        if (roleCode == null || roleCode.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "角色编码必填");
        }
        Map<String, Object> role = mapper.findRoleByCode(tenantId, roleCode);
        if (role == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "角色不存在: " + roleCode);
        }
        return role;
    }

    private void assertParent(String menuCode, String parentCode, String end) {
        if (parentCode == null || parentCode.isBlank()) {
            return;
        }
        if (parentCode.equals(menuCode)) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "父菜单不能是自身");
        }
        Map<String, Object> parent = mapper.findMenu("0", parentCode);
        if (parent == null) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "父菜单不存在: " + parentCode);
        }
        if (!end.equals(text(parent.get("end")))) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "父子菜单必须属于同一端");
        }
    }

    private static void requireCommand(MenuCommand command) {
        if (command == null || command.menuCode() == null || command.menuCode().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "菜单编码必填");
        }
        if (command.title() == null || command.title().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "菜单标题必填");
        }
        if (command.end() == null || command.end().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "端标识必填");
        }
    }

    private static Map<String, Object> menuRow(String menuCode, String parentCode, String menuType,
                                               String title, String path, String component,
                                               String icon, int sortNo, String end,
                                               String permissionCode, boolean visible,
                                               boolean keepAlive, String externalLink,
                                               String operator) {
        Map<String, Object> menu = new LinkedHashMap<>();
        menu.put("tenantId", "0");
        menu.put("menuCode", menuCode);
        menu.put("parentCode", blankToNull(parentCode));
        menu.put("menuType", menuType);
        menu.put("title", title.trim());
        menu.put("path", normalizePath(path));
        menu.put("component", normalizeComponent(component));
        menu.put("icon", blankToNull(icon));
        menu.put("sortNo", sortNo);
        menu.put("end", end);
        menu.put("permissionCode", permissionCode);
        menu.put("visible", visible);
        menu.put("keepAlive", keepAlive);
        menu.put("externalLink", externalLink);
        menu.put("status", "ACTIVE");
        menu.put("builtin", false);
        menu.put("operator", operator == null ? "system" : operator);
        return menu;
    }

    private static String normalizeEnd(String end) {
        String normalized = end == null ? "" : end.trim().toLowerCase(Locale.ROOT);
        if (!ENDS.contains(normalized)) {
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "端标识只能是 op/sp/mch/dm/cs：" + end);
        }
        return normalized;
    }

    /** 菜单类型：DIR 目录 / MENU 菜单 / BUTTON 按钮；历史行缺省按 MENU。 */
    private static String normalizeMenuType(String menuType) {
        if (menuType == null || menuType.isBlank()) {
            return "MENU";
        }
        String normalized = menuType.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("DIR", "MENU", "BUTTON").contains(normalized)) {
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "菜单类型只能是 DIR/MENU/BUTTON：" + menuType);
        }
        return normalized;
    }

    /** 按钮类型必须填权限码：按钮的存在意义就是承载一个可判定动作（§3.9）。 */
    private static void assertButtonPermission(String menuType, String permissionCode) {
        if ("BUTTON".equals(menuType) && (permissionCode == null || permissionCode.isBlank())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "按钮类型必须填写权限码（§3.9）");
        }
    }

    private static String normalizeComponent(String component) {
        if (component == null || component.isBlank()) {
            return null;
        }
        String value = component.trim();
        if (value.length() > 128) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "组件路径不能超过 128 字符");
        }
        return value;
    }

    /** 外链只允许 http/https，避免把 javascript: 之类写进菜单配置。 */
    private static String normalizeExternalLink(String externalLink) {
        if (externalLink == null || externalLink.isBlank()) {
            return null;
        }
        String value = externalLink.trim();
        if (!value.startsWith("https://") && !value.startsWith("http://")) {
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "外链地址必须以 http:// 或 https:// 开头");
        }
        if (value.length() > 512) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "外链地址不能超过 512 字符");
        }
        return value;
    }

    private static String normalizeStatus(String status) {
        String normalized = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(normalized)) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "状态只能是 ACTIVE/DISABLED");
        }
        return normalized;
    }

    /** 权限码必须已在 PermissionCodes 注册，避免菜单配置成为自造权限点的入口。 */
    private static String normalizePermission(String permissionCode) {
        if (permissionCode == null || permissionCode.isBlank()) {
            return null;
        }
        String code = permissionCode.trim();
        if (!PermissionCodes.ALL.contains(code)) {
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "权限码未注册：" + code + "（只允许 PermissionCodes 内的码）");
        }
        return code;
    }

    private static String normalizePath(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        String value = path.trim();
        if (!value.startsWith("/")) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "菜单路径必须以 / 开头");
        }
        return value;
    }

    private static int sortNo(Integer value) {
        return value == null ? 0 : value;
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

    private static void requireTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "取不到租户，拒绝访问");
        }
    }

    private static boolean flag(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof Number n) {
            return n.intValue() != 0;
        }
        return value != null && "true".equalsIgnoreCase(String.valueOf(value));
    }

    private static int number(Object value) {
        return value instanceof Number n ? n.intValue() : 0;
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static String textOrDefault(Object value, String defaultValue) {
        String text = text(value);
        return text.isEmpty() ? defaultValue : text;
    }

    private static String textOrNull(Object value) {
        String text = text(value);
        return text.isEmpty() ? null : text;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void audit(String tenantId, String operator, String module, String action,
                       String targetRef, Object before, Object after) {
        LogWriteApi api = logWriteApiProvider == null ? null : logWriteApiProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        try {
            api.appendOpLog(new LogWriteApi.OpLogEntry(
                    tenantId, operator, module, action, targetRef,
                    before == null ? null : json(before), json(after),
                    TraceContext.traceId()));
        } catch (Exception ignored) {
            // 审计写失败不得阻断配置主链路；失败信息由治理域内部记录。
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
