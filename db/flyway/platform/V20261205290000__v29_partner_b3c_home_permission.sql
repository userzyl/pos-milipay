-- V29：P2-14 B3c 服务商首页权限码（P-SP-01）。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('sp.home.read','服务商首页聚合','sp','home','read','P-SP-01','/v1/partner/home','L1','PUBLISHED',NOW(3),'v29')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v29', NOW(3)
FROM `role` r
JOIN `permission_code` p ON p.perm_code = 'sp.home.read'
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
