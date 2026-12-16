package com.pay.milipay.identity.service;

import java.util.List;
import java.util.Map;

/**
 * 菜单定义 + 角色-菜单授权 + 人员有效菜单（§3.9、§3.11.4、§15.3、§18.1）。
 *
 * <p>平台模板固定 {@code tenant_id='0'}，只有平台可读写；租户授权只落在本租户。
 * 菜单支持新增/修改/删除与启停；删除前必须无子菜单，并同步清理角色菜单授权。所有写操作必须留痕。</p>
 */
public interface MenuConfigService {

    /** 平台模板菜单树；end 为空返回全部端。 */
    List<Map<String, Object>> tree(String end);

    /** 新建菜单。menuCode 创建后不可改。 */
    Map<String, Object> create(MenuCommand command, String operator);

    /** 编辑菜单展示/授权字段；不修改 menuCode 与租户。 */
    Map<String, Object> edit(MenuCommand command, String operator);

    /** 启停。 */
    Map<String, Object> changeStatus(String menuCode, String status, String operator);

    /** 删除菜单：存在子菜单时拒绝；同时清理角色菜单授权。 */
    Map<String, Object> deleteMenu(String menuCode, String operator);

    /** 批量排序。 */
    void sort(List<MenuSortItem> items, String operator);

    /** 角色已授权菜单编码（本租户）。 */
    List<String> roleMenus(String tenantId, String roleCode);

    /**
     * 保存角色-菜单授权。
     *
     * @param grantorPermissions 授予者当前令牌内的权限码；所选菜单的权限码必须是它的子集
     */
    Map<String, Object> saveRoleMenus(String tenantId, String roleCode, List<String> menuCodes,
                                      List<String> grantorPermissions, String operator);

    /** 当前令牌角色的有效菜单树（只含已授权、ACTIVE、visible、权限码在令牌内）。 */
    List<Map<String, Object>> effectiveTree(String tenantId, List<String> roleCodes,
                                            List<String> permissionCodes);

    /** 菜单写入命令。menuType：DIR 目录 / MENU 菜单 / BUTTON 按钮。 */
    record MenuCommand(String menuCode, String parentCode, String menuType, String title,
                       String path, String component, String icon, Integer sortNo, String end,
                       String permissionCode, Boolean visible, Boolean keepAlive,
                       String externalLink) {
    }

    /** 排序项。 */
    record MenuSortItem(String menuCode, Integer sortNo) {
    }
}
