-- V98（P1-4 / 37 号审计 §4 第 4 项）：补两个有注解但无种子的权限码。
-- 缺口：finance.profitbill.legacyhandle（F10：/v1/admin/settle/profit/bill/legacy-balance* 三个端点）
--       channel.source.readiness（M01：/v1/admin/source/readiness 自检端点）
-- 均已在 PermissionCodes 登记，但无 permission_code 行 → 所有角色 403。
-- 授予：平台租户内置 ADMIN（对齐 V86/V87/V94 写法：permission_code 直接 INSERT，
--       role_permission 用 INSERT IGNORE；permission_code 由 uk_1(perm_code) 保证唯一，
--       Flyway 版本化迁移仅执行一次，重复执行由 uk_1 拦截不产生重复行）。
-- 回滚：
--   DELETE FROM role_permission WHERE perm_code IN
--     ('finance.profitbill.legacyhandle','channel.source.readiness');
--   DELETE FROM permission_code WHERE perm_code IN
--     ('finance.profitbill.legacyhandle','channel.source.readiness');

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('finance.profitbill.legacyhandle','存量分润改派/作废','finance','profitbill','legacyhandle','P-OP-13','/v1/admin/settle/profit/bill/legacy-balance','L3','PUBLISHED',NOW(3),'v98'),
  ('channel.source.readiness','号源就绪自检','channel','source','readiness','P-OP-12','/v1/admin/source/readiness','L1','PUBLISHED',NOW(3),'v98');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v98', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('finance.profitbill.legacyhandle','channel.source.readiness')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
