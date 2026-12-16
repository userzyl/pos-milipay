-- V45：GV-31 遗留 4——补 SP_ADMIN 角色模板与存量服务商管理员授权。
-- 与 V36/V38/V43 同模式：模板在 tenant=0，存量租户按 owner_type='SP' + ACTIVE 补授。
INSERT INTO `role` (role_code, role_name, tenant_id, owner_type, builtin, status, remark)
VALUES ('SP_ADMIN','服务商管理员','0','SP',1,'ACTIVE','服务商端角色模板')
ON DUPLICATE KEY UPDATE status='ACTIVE', remark=VALUES(remark);

-- 1) tenant=0 模板：全部 sp.* 码。
INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, p.perm_code, 'v45', NOW(3)
FROM `role` r JOIN `permission_code` p
  ON r.tenant_id = '0' AND r.role_code = 'SP_ADMIN'
 AND p.perm_code LIKE 'sp.%';

-- 2) 存量 ACTIVE 服务商管理员角色：按模板同一谓词补授。
INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT r.tenant_id, r.id, p.perm_code, 'v45', NOW(3)
FROM `role` r JOIN `permission_code` p
  ON p.perm_code LIKE 'sp.%'
WHERE r.tenant_id <> '0'
  AND r.owner_type = 'SP'
  AND r.role_code = 'SP_ADMIN'
  AND r.status = 'ACTIVE';
