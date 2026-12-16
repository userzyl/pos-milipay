-- V30：运营端工作台聚合接口权限码（/v1/admin/workbench）。
-- 回滚：删除本文件新增的 permission_code / role_permission 行。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('admin.workbench.read','运营工作台聚合查询','platform','workbench','read','P-OP-01','/v1/admin/workbench','L1','PUBLISHED',NOW(3),'v30')
ON DUPLICATE KEY UPDATE `perm_name` = VALUES(`perm_name`);

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, 'admin.workbench.read', 'v30', NOW(3)
FROM `role` r
WHERE r.role_code = 'ADMIN' AND r.tenant_id = '0';
