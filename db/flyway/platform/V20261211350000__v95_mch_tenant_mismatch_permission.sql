-- V95（S04 / 裁决 20）：商户租户脏数据只读报告权限码。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('merchant.profile.readmismatch','商户租户脏数据报告','merchant','profile','readmismatch','P-OP-06','/v1/admin/mch/tenant-mismatch','L2','PUBLISHED',NOW(3),'v95');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v95', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('merchant.profile.readmismatch')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
