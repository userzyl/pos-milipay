-- V111（M07）：双人确认入口权限码补齐。
-- 背景：F-02 启动校验（fail-closed）要求 /v1/admin/** 端点必须声明 @RequirePermission；
--       双人确认三端点此前只有 requirePlatform。本迁移补齐权限码与平台 ADMIN 授予。
-- 回滚：
--   DELETE FROM role_permission WHERE perm_code IN
--     ('govern.dualconfirm.initiate','govern.dualconfirm.decide','govern.dualconfirm.read');
--   DELETE FROM permission_code WHERE perm_code IN
--     ('govern.dualconfirm.initiate','govern.dualconfirm.decide','govern.dualconfirm.read');

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('govern.dualconfirm.initiate','双人确认发起','govern','dualconfirm','initiate','P-OP-01','/v1/admin/dual-confirm/initiate','L2','PUBLISHED',NOW(3),'v111'),
  ('govern.dualconfirm.decide','双人确认批准/驳回','govern','dualconfirm','decide','P-OP-01','/v1/admin/dual-confirm/{id}/decide','L3','PUBLISHED',NOW(3),'v111'),
  ('govern.dualconfirm.read','双人确认查询','govern','dualconfirm','read','P-OP-01','/v1/admin/dual-confirm/{id}','L1','PUBLISHED',NOW(3),'v111')
ON DUPLICATE KEY UPDATE `perm_name` = VALUES(`perm_name`);

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v111', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('govern.dualconfirm.initiate','govern.dualconfirm.decide','govern.dualconfirm.read')
WHERE r.role_code = 'ADMIN' AND r.tenant_id = '0';
