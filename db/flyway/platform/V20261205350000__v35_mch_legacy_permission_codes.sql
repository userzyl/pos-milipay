-- V35：B5 P1 权限四族覆盖，legacy 商户进件/实体入口补码。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('mch.apply.read','商户进件列表','mch','apply','read','P-MC-06','/v1/mch/apply/list','L1','PUBLISHED',NOW(3),'v35'),
  ('mch.apply.write','商户进件提交','mch','apply','write','P-MC-06','/v1/mch/apply','L2','PUBLISHED',NOW(3),'v35'),
  ('mch.entity.read','商户实体只读','mch','entity','read','P-MC-12','/v1/mch/entity/{type}','L1','PUBLISHED',NOW(3),'v35'),
  ('mch.entity.write','商户实体写入','mch','entity','write','P-MC-12','/v1/mch/entity/{type}','L2','PUBLISHED',NOW(3),'v35')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v35', NOW(3)
FROM `role` r
JOIN `permission_code` p ON p.perm_code IN ('mch.apply.read','mch.apply.write','mch.entity.read','mch.entity.write')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
