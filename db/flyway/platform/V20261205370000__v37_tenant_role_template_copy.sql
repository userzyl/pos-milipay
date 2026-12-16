-- V37：B5R3-P3-1 把 DM/MCH 模板权限复制到既有租户角色（按 owner_type）。
-- 新租户开通入口仍建议复用模板；本迁移保证存量 DM_V33 等角色可用新码。
INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT r.tenant_id, r.id, p.perm_code, 'v37', NOW(3)
FROM `role` r JOIN `permission_code` p
  ON r.owner_type = 'DIRECT' AND r.tenant_id <> '0' AND p.perm_code LIKE 'dm.%'
WHERE r.status = 'ACTIVE';

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT r.tenant_id, r.id, p.perm_code, 'v37', NOW(3)
FROM `role` r JOIN `permission_code` p
  ON r.owner_type = 'MCH' AND r.tenant_id <> '0' AND p.perm_code LIKE 'mch.%'
WHERE r.status = 'ACTIVE';
