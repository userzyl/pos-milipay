const fs=require('fs');
function rw(file, fn){const p=file;let raw=fs.readFileSync(p,'utf8');const crlf=raw.includes('\r\n');let t=crlf?raw.replace(/\r\n/g,'\n'):raw;t=fn(t);fs.writeFileSync(p,crlf?t.replace(/\n/g,'\r\n'):t);}
// 1) PermissionCodes
rw('pay-shared/pay-contracts/src/main/java/com/pay/milipay/contracts/identity/PermissionCodes.java', t=>{
  if(!t.includes('SYS_MENU_DELETE')){
    t=t.replace('    public static final String SYS_MENU_EDIT = "sys.menu.edit";', '    public static final String SYS_MENU_EDIT = "sys.menu.edit";\n    public static final String SYS_MENU_DELETE = "sys.menu.delete";');
    t=t.replace('            SYS_MENU_STATUS, SYS_MENU_SORT, SYS_MENU_GRANT,', '            SYS_MENU_STATUS, SYS_MENU_SORT, SYS_MENU_GRANT, SYS_MENU_DELETE,');
  }
  return t;
});
// 2) Mapper interface
rw('pay-modules/pay-identity/src/main/java/com/pay/milipay/identity/mapper/MenuConfigMapper.java', t=>{
  if(!t.includes('deleteMenu(')){
    t=t.replace('    int updateMenuSort(@Param("tenantId") String tenantId,', '    int deleteMenu(@Param("tenantId") String tenantId,\n                    @Param("menuCode") String menuCode);\n\n    int deleteRoleMenuGrants(@Param("menuCode") String menuCode);\n\n    int updateMenuSort(@Param("tenantId") String tenantId,');
  }
  return t;
});
// 3) Mapper XML
rw('pay-modules/pay-identity/src/main/resources/mapper/identity/MenuConfigMapper.xml', t=>{
  if(!t.includes('m.created_at AS created_at')){
    t=t.replace('        m.status AS status, m.builtin AS builtin, m.tenant_id AS tenant_id', '        m.status AS status, m.builtin AS builtin, m.tenant_id AS tenant_id,\n        m.created_at AS created_at');
  }
  if(!t.includes('<delete id="deleteMenu">')){
    t=t.replace('    <update id="updateMenuSort">', `    <delete id="deleteRoleMenuGrants">
        DELETE FROM role_menu WHERE menu_code = #{menuCode}
    </delete>

    <delete id="deleteMenu">
        DELETE FROM sys_menu WHERE tenant_id = #{tenantId} AND menu_code = #{menuCode}
    </delete>

    <update id="updateMenuSort">`);
  }
  return t;
});
// 4) Service interface
rw('pay-modules/pay-identity/src/main/java/com/pay/milipay/identity/service/MenuConfigService.java', t=>{
  t=t.replace(' * <p>平台模板固定 {@code tenant_id=\'0\'}，只有平台可读写；租户授权只落在本租户。\n * 菜单不可物理删除，只能停用。所有写操作必须留痕（改前/改后/操作人/影响角色数）。</p>', ' * <p>平台模板固定 {@code tenant_id=\'0\'}，只有平台可读写；租户授权只落在本租户。\n * 菜单支持新增/修改/删除与启停；删除前必须无子菜单，并同步清理角色菜单授权。所有写操作必须留痕。</p>');
  if(!t.includes('deleteMenu(')){
    t=t.replace('    /** 启停：禁止物理删除。 */\n    Map<String, Object> changeStatus(String menuCode, String status, String operator);', '    /** 启停。 */\n    Map<String, Object> changeStatus(String menuCode, String status, String operator);\n\n    /** 删除菜单：存在子菜单时拒绝；同时清理角色菜单授权。 */\n    Map<String, Object> deleteMenu(String menuCode, String operator);');
  }
  return t;
});
// 5) Service impl
rw('pay-modules/pay-identity/src/main/java/com/pay/milipay/identity/service/impl/MenuConfigServiceImpl.java', t=>{
  if(!t.includes('deleteMenu(String menuCode, String operator)')){
    t=t.replace('    @Override\n    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)\n    public void sort(', `    @Override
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
    public void sort(`);
  }
  return t;
});
// 6) Controller
rw('pay-modules/pay-identity/src/main/java/com/pay/milipay/identity/controller/admin/MenuAdminController.java', t=>{
  t=t.replace('    public record MenuSortRequest(@JsonProperty("items") List<MenuSortItem> items) {\n    }', '    public record MenuSortRequest(@JsonProperty("items") List<MenuSortItem> items) {\n    }\n\n    public record MenuDeleteRequest(@JsonProperty("menu_code") String menuCode) {\n    }');
  t=t.replace(`    /** 启停；没有删除接口：菜单不可物理删除。 */
    @PostMapping("/v1/admin/govern/menus/status")`, `    /** 启停。 */
    @PostMapping("/v1/admin/govern/menus/status")`);
  if(!t.includes('/menus/delete')){
    t=t.replace('    @PostMapping("/v1/admin/govern/menus/sort")', `    /** 删除菜单：存在子菜单时拒绝；同步清理角色授权。 */
    @PostMapping("/v1/admin/govern/menus/delete")
    @RequirePermission(PermissionCodes.SYS_MENU_DELETE)
    public Result<Map<String, Object>> deleteMenu(@RequestBody MenuDeleteRequest request) {
        requirePlatform();
        if (request == null || request.menuCode() == null || request.menuCode().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.deleteMenu(request.menuCode(), operator()));
    }

    @PostMapping("/v1/admin/govern/menus/sort")`);
  }
  return t;
});
console.log('backend menu delete patched');
