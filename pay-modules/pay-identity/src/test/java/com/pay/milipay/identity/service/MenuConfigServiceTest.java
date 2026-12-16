package com.pay.milipay.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.identity.mapper.MenuConfigMapper;
import com.pay.milipay.identity.service.impl.MenuConfigServiceImpl;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** 菜单授权子集拒绝 / 有效菜单裁剪 / 启停不物理删除（§3.9、§3.11.4、§18.2）。 */
class MenuConfigServiceTest {

    private final MenuConfigMapper mapper = mock(MenuConfigMapper.class);
    private final MenuConfigService service = new MenuConfigServiceImpl(mapper);

    @Test
    void roleGrantRejectsPermissionOutsideGrantorSubsetAndNamesConflict() {
        when(mapper.findRoleByCode("t1", "OPS")).thenReturn(role(9L));
        when(mapper.findGrantableMenus("t1", List.of("op.channel.cost")))
                .thenReturn(List.of(menu("op.channel.cost", PermissionCodes.CHANNEL_COST_READ)));

        assertThatThrownBy(() -> service.saveRoleMenus("t1", "OPS", List.of("op.channel.cost"),
                List.of(PermissionCodes.MCH_TRADE_READ), "acc"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining(PermissionCodes.CHANNEL_COST_READ);
        verify(mapper, never()).deleteRoleMenus(anyString(), any());
    }

    @Test
    void roleGrantRejectsMissingOrCrossTenantMenu() {
        when(mapper.findRoleByCode("t1", "OPS")).thenReturn(role(9L));
        when(mapper.findGrantableMenus("t1", List.of("other.tenant.menu"))).thenReturn(List.of());

        assertThatThrownBy(() -> service.saveRoleMenus("t1", "OPS", List.of("other.tenant.menu"),
                List.of(), "acc"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("other.tenant.menu");
    }

    @Test
    void roleGrantSavesCodesWhenWithinSubsetAndNoExclusivityConflict() {
        when(mapper.findRoleByCode("t1", "OPS")).thenReturn(role(9L));
        when(mapper.findGrantableMenus("t1", List.of("mch.trade.orders")))
                .thenReturn(List.of(menu("mch.trade.orders", PermissionCodes.MCH_TRADE_READ)));
        when(mapper.findRoleMenuCodes("t1", "OPS")).thenReturn(List.of("mch.trade.orders"));

        Map<String, Object> result = service.saveRoleMenus("t1", "OPS",
                List.of("mch.trade.orders"), List.of(PermissionCodes.MCH_TRADE_READ), "acc");

        verify(mapper).deleteRoleMenus("t1", 9L);
        verify(mapper).insertRoleMenu("t1", 9L, "mch.trade.orders", "acc");
        assertThat(result.get("role_code")).isEqualTo("OPS");
        assertThat(result.get("menu_codes")).isEqualTo(List.of("mch.trade.orders"));
    }

    @Test
    void effectiveTreeKeepsOnlyActiveVisibleMenusWithPermissionInToken() {
        when(mapper.findEffectiveMenus(eq("t1"), anyList(), anyList())).thenReturn(List.of(
                row("mch.workbench", null, "工作台", "/mch/home", 10, null, true, "ACTIVE"),
                row("mch.trade", null, "交易", null, 20, null, true, "ACTIVE"),
                row("mch.trade.orders", "mch.trade", "交易查询", "/mch/trades", 10,
                        PermissionCodes.MCH_TRADE_READ, true, "ACTIVE"),
                row("mch.trade.refunds", "mch.trade", "退款", "/mch/refunds", 20,
                        PermissionCodes.MCH_REFUND_APPROVE, true, "ACTIVE"),
                row("mch.trade.recon", "mch.trade", "对账", "/mch/recon", 30,
                        PermissionCodes.MCH_RECON_READ, true, "DISABLED"),
                row("mch.trade.hidden", "mch.trade", "隐藏", "/mch/hidden", 40, null, false, "ACTIVE")));

        List<Map<String, Object>> tree = service.effectiveTree("t1", List.of("MCH_VIEWER"),
                List.of(PermissionCodes.MCH_TRADE_READ));

        assertThat(tree).extracting(node -> node.get("menu_code"))
                .containsExactly("mch.workbench", "mch.trade");
        assertThat(children(tree.get(1))).extracting(node -> node.get("menu_code"))
                .containsExactly("mch.trade.orders");
    }

    @Test
    void effectiveTreeRejectsMissingTenantOrRolesInsteadOfReturningEmptyList() {
        assertThatThrownBy(() -> service.effectiveTree("", List.of("ADMIN"), List.of()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("取不到租户");
        assertThatThrownBy(() -> service.effectiveTree("t1", List.of(), List.of()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("取不到当前账号角色");
    }

    @Test
    void buttonMenuWithoutPermissionCodeIsRejected() {
        when(mapper.findMenu("0", "op.test.button")).thenReturn(null);
        assertThatThrownBy(() -> service.create(new MenuConfigService.MenuCommand(
                "op.test.button", null, "BUTTON", "测试按钮", null, null, null, 10, "op",
                null, true, false, null), "acc"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("按钮类型必须填写权限码");
        verify(mapper, never()).insertMenu(any());
    }

    @Test
    void createPersistsMenuTypeComponentAndKeepAlive() {
        Map<String, Object> saved = new LinkedHashMap<>();
        saved.put("menu_code", "op.govern.depts");
        saved.put("menu_type", "MENU");
        saved.put("component", "govern/DeptPanel");
        Map<String, Object> parent = new LinkedHashMap<>();
        parent.put("menu_code", "op.govern");
        parent.put("end", "op");
        when(mapper.findMenu("0", "op.govern")).thenReturn(parent);
        when(mapper.findMenu("0", "op.govern.depts")).thenReturn(null, saved);

        service.create(new MenuConfigService.MenuCommand("op.govern.depts", "op.govern", "MENU",
                "部门管理", "/admin/govern", "govern/DeptPanel", null, 35, "op",
                PermissionCodes.SYS_DEPT_READ, true, true, null), "acc");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(mapper).insertMenu(captor.capture());
        assertThat(captor.getValue()).containsEntry("menuType", "MENU")
                .containsEntry("component", "govern/DeptPanel")
                .containsEntry("keepAlive", true)
                .containsEntry("permissionCode", PermissionCodes.SYS_DEPT_READ);
    }

    @Test
    void deleteMenuRejectsParentWithChildrenAndDeletesLeafWithRoleGrants() {
        Map<String, Object> before = row("op.govern.menus", "op.govern", "菜单配置",
                "/admin/govern", 30, PermissionCodes.GOV_MENU_READ, true, "ACTIVE");
        Map<String, Object> child = row("op.govern.menus.child", "op.govern.menus", "子菜单",
                "/admin/govern/child", 10, PermissionCodes.GOV_MENU_READ, true, "ACTIVE");
        when(mapper.findMenu("0", "op.govern.menus")).thenReturn(before);
        when(mapper.findMenus("0", "mch")).thenReturn(List.of(before, child));

        assertThatThrownBy(() -> service.deleteMenu("op.govern.menus", "acc"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("子菜单");
        verify(mapper, never()).deleteMenu(anyString(), anyString());

        when(mapper.findMenus("0", "mch")).thenReturn(List.of(before));
        when(mapper.countRolesByMenu("0", "op.govern.menus")).thenReturn(3L);

        Map<String, Object> result = service.deleteMenu("op.govern.menus", "acc");

        verify(mapper).deleteRoleMenuGrants("op.govern.menus");
        verify(mapper).deleteMenu("0", "op.govern.menus");
        assertThat(result.get("deleted")).isEqualTo(true);
    }

    private static Map<String, Object> role(long roleId) {
        Map<String, Object> role = new LinkedHashMap<>();
        role.put("roleId", roleId);
        role.put("roleCode", "OPS");
        role.put("status", "ACTIVE");
        return role;
    }

    private static Map<String, Object> menu(String code, String permission) {
        Map<String, Object> menu = new LinkedHashMap<>();
        menu.put("menu_code", code);
        menu.put("permission_code", permission);
        menu.put("status", "ACTIVE");
        return menu;
    }

    private static Map<String, Object> row(String code, String parent, String title, String path,
                                           int sortNo, String permission, boolean visible,
                                           String status) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("menu_code", code);
        row.put("parent_code", parent);
        row.put("title", title);
        row.put("path", path);
        row.put("sort_no", sortNo);
        row.put("end", "mch");
        row.put("permission_code", permission);
        row.put("visible", visible);
        row.put("status", status);
        return row;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> children(Map<String, Object> node) {
        return (List<Map<String, Object>>) node.get("children");
    }
}
