-- V33：菜单管理新增「删除」权限码（/v1/admin/govern/menus/delete）。
-- 回滚：删除本文件新增的 permission_code / role_permission 行。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('sys.menu.delete','菜单删除','system','menu','delete','p-op-menu-config','/v1/admin/govern/menus/delete','L3','PUBLISHED',NOW(3),'v33')
ON DUPLICATE KEY UPDATE `perm_name` = VALUES(`perm_name`);

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, 'sys.menu.delete', 'v33', NOW(3)
FROM `role` r
WHERE r.role_code = 'ADMIN' AND r.tenant_id = '0';
