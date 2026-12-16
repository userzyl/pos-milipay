-- V38：纠正 V37 的过宽授权。保留 V37 checksum 不改。
-- 删除 V37 按 owner_type 全量复制到所有 DIRECT/MCH 角色的授权；
-- 只重新授予租户内 DM_ADMIN / MCH_ADMIN 管理员角色。
DELETE rp FROM `role_permission` rp
JOIN `role` r ON r.id = rp.role_id AND r.tenant_id = rp.tenant_id
WHERE rp.granted_by = 'v37';

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT r.tenant_id, r.id, p.perm_code, 'v38', NOW(3)
FROM `role` r JOIN `permission_code` p
  ON r.owner_type = 'DIRECT' AND r.tenant_id <> '0'
     AND r.role_code = 'DM_ADMIN' AND p.perm_code LIKE 'dm.%'
WHERE r.status = 'ACTIVE';

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT r.tenant_id, r.id, p.perm_code, 'v38', NOW(3)
FROM `role` r JOIN `permission_code` p
  ON r.owner_type = 'MCH' AND r.tenant_id <> '0'
     AND r.role_code = 'MCH_ADMIN' AND p.perm_code LIKE 'mch.%'
WHERE r.status = 'ACTIVE';
