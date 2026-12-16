-- V36：B5R2-P2-2 把 DM/MCH 新码授到对应角色模板（tenant 0）。
INSERT INTO `role` (role_code, role_name, tenant_id, owner_type, builtin, status, remark)
VALUES ('DM_ADMIN','直连管理员','0','DIRECT',1,'ACTIVE','直连端角色模板'),
       ('MCH_ADMIN','商户管理员','0','MCH',1,'ACTIVE','商户端角色模板')
ON DUPLICATE KEY UPDATE status='ACTIVE', remark=VALUES(remark);

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, p.perm_code, 'v36', NOW(3)
FROM `role` r JOIN `permission_code` p
  ON r.tenant_id='0' AND r.role_code='DM_ADMIN' AND p.perm_code LIKE 'dm.%';

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, p.perm_code, 'v36', NOW(3)
FROM `role` r JOIN `permission_code` p
  ON r.tenant_id='0' AND r.role_code='MCH_ADMIN' AND p.perm_code LIKE 'mch.%';
