-- V32：租户管理新增「修改 / 删除」权限码（/v1/admin/govern/tenants/update|delete）。
-- 回滚：删除本文件新增的 permission_code / role_permission 行。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('saas.tenant.update','租户修改','saas','tenant','update','P-OP-14','/v1/admin/govern/tenants/update','L2','PUBLISHED',NOW(3),'v32'),
  ('saas.tenant.delete','租户删除','saas','tenant','delete','P-OP-14','/v1/admin/govern/tenants/delete','L3','PUBLISHED',NOW(3),'v32')
ON DUPLICATE KEY UPDATE `perm_name` = VALUES(`perm_name`);

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, p.perm_code, 'v32', NOW(3)
FROM `role` r
JOIN (SELECT 'saas.tenant.update' AS perm_code UNION ALL SELECT 'saas.tenant.delete') p
WHERE r.role_code = 'ADMIN' AND r.tenant_id = '0';
