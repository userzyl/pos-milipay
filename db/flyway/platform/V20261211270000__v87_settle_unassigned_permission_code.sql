-- V87（F05）：结算待归属分录查询权限码（N-P2-6 一码一接口）。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('finance.settle.unassignedread','结算待归属分录查询','finance','settle','unassignedread','P-OP-08','/v1/admin/settle/unassigned-entries','L2','PUBLISHED',NOW(3),'v87');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v87', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('finance.settle.unassignedread')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
