package com.pay.milipay.identity.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 菜单定义 / 角色-菜单授权 / 人员有效菜单的持久化（§3.9、§3.11.4、§15.3）。
 *
 * <p>SQL 全部在 {@code mapper/identity/MenuConfigMapper.xml}。平台模板固定
 * {@code tenant_id='0'}；所有查询显式带 tenant_id，不接收裸 SQL 片段。</p>
 */
@Mapper
public interface MenuConfigMapper {

    /** 平台模板菜单（含停用/隐藏，供配置页编辑）；end 为空时返回全部端。 */
    List<Map<String, Object>> findMenus(@Param("tenantId") String tenantId,
                                        @Param("end") String end);

    Map<String, Object> findMenu(@Param("tenantId") String tenantId,
                                 @Param("menuCode") String menuCode);

    /**
     * 当前租户可选菜单：本租户覆盖优先，其次平台模板；不返回他租户菜单。
     * 用于校验角色授权范围。
     */
    List<Map<String, Object>> findGrantableMenus(@Param("tenantId") String tenantId,
                                                 @Param("menuCodes") List<String> menuCodes);

    /** 当前令牌角色已授权且状态/可见性/权限码均满足的菜单。 */
    List<Map<String, Object>> findEffectiveMenus(@Param("tenantId") String tenantId,
                                                 @Param("roleCodes") List<String> roleCodes,
                                                 @Param("permissionCodes") List<String> permissionCodes);

    int insertMenu(@Param("menu") Map<String, Object> menu);

    int updateMenu(@Param("menu") Map<String, Object> menu);

    int updateMenuStatus(@Param("tenantId") String tenantId,
                         @Param("menuCode") String menuCode,
                         @Param("status") String status,
                         @Param("operator") String operator);

    int deleteMenu(@Param("tenantId") String tenantId,
                    @Param("menuCode") String menuCode);

    int deleteRoleMenuGrants(@Param("menuCode") String menuCode);

    int updateMenuSort(@Param("tenantId") String tenantId,
                       @Param("menuCode") String menuCode,
                       @Param("sortNo") int sortNo,
                       @Param("operator") String operator);

    Map<String, Object> findRoleByCode(@Param("tenantId") String tenantId,
                                       @Param("roleCode") String roleCode);

    List<String> findRoleMenuCodes(@Param("tenantId") String tenantId,
                                   @Param("roleCode") String roleCode);

    int deleteRoleMenus(@Param("tenantId") String tenantId,
                        @Param("roleId") Long roleId);

    int insertRoleMenu(@Param("tenantId") String tenantId,
                       @Param("roleId") Long roleId,
                       @Param("menuCode") String menuCode,
                       @Param("operator") String operator);

    /** 一个菜单被多少个角色持有：启停/编辑/排序审计的"影响角色数"。 */
    long countRolesByMenu(@Param("tenantId") String tenantId,
                          @Param("menuCode") String menuCode);

    /** 批量排序时一次统计去重后的影响角色数。 */
    long countRolesByMenus(@Param("tenantId") String tenantId,
                           @Param("menuCodes") List<String> menuCodes);
}
