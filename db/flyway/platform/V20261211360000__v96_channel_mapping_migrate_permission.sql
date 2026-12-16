-- V96（P-D1）：存量凭证 → 商户渠道映射台账迁移权限码（预览/执行，执行需双人确认）。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('channel.mapping.migrate','存量凭证转台账迁移','channel','mapping','migrate','P-OP-17','/v1/admin/channel-mapping/migrate-from-credential','L3','PUBLISHED',NOW(3),'v96');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v96', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('channel.mapping.migrate')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
