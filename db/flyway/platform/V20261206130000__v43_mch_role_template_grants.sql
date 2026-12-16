-- V43：P2-1 修复 B6c 授权闭环（B6c 第二轮复测）。
-- 背景：V42 只把 4 个新码授予 tenant=0 的 ADMIN；MCH_ADMIN 角色模板与租户内 MCH_ADMIN
-- 均无码，真实商户调用 4 个 MCH 端点全部 403。本迁移不改权限码，只补授权，
-- 沿用 V36（模板授权）与 V38（租户角色按 owner_type/role_code/status 收敛授权）的既有模式。
-- 约定：新租户开通复制 MCH_ADMIN 模板授权；本迁移对既有 ACTIVE 租户管理员角色一次性补齐。

-- 1) 模板兜底：模板缺失时先确保存在（与 V36 等价、幂等），再按模板身份补授 4 码。
INSERT INTO `role` (role_code, role_name, tenant_id, owner_type, builtin, status, remark)
VALUES ('MCH_ADMIN','商户管理员','0','MCH',1,'ACTIVE','商户端角色模板')
ON DUPLICATE KEY UPDATE status='ACTIVE', remark=VALUES(remark);

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, p.perm_code, 'v43', NOW(3)
FROM `role` r JOIN `permission_code` p
  ON r.tenant_id = '0' AND r.role_code = 'MCH_ADMIN'
     AND p.perm_code IN ('mch.trade.export','mch.settlement.download',
                         'mch.export.task.read','mch.export.task.download');

-- 2) 既有租户的 ACTIVE MCH_ADMIN 角色补授（谓词与 V38 一致，不使用手工插码/手工授权）。
INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT r.tenant_id, r.id, p.perm_code, 'v43', NOW(3)
FROM `role` r JOIN `permission_code` p
  ON r.owner_type = 'MCH' AND r.tenant_id <> '0'
     AND r.role_code = 'MCH_ADMIN' AND r.status = 'ACTIVE'
     AND p.perm_code IN ('mch.trade.export','mch.settlement.download',
                         'mch.export.task.read','mch.export.task.download');
