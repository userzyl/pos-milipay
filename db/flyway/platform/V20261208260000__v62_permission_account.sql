-- V62（P1 B-13 / §3.11.2）：账号生命周期八类动作的权限码登记。
--
-- 背景：新增 11 个账号治理端点。原只有一个 gov.account.read 聚合码，
-- 若写动作复用它，会触发 N-P2-6「一码一接口」门禁，且语义上"能看就能改"。
-- page_ref 依据 08 页面清单 P-OP-11（平台治理：账号、角色、状态）。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('gov.account.create','账号新建','gov','account','create','P-OP-11','/v1/admin/govern/accounts/create','L3','PUBLISHED',NOW(3),'v62'),
  ('gov.account.edit','账号编辑','gov','account','edit','P-OP-11','/v1/admin/govern/accounts/edit','L2','PUBLISHED',NOW(3),'v62'),
  ('gov.account.disable','账号停用','gov','account','disable','P-OP-11','/v1/admin/govern/accounts/disable','L3','PUBLISHED',NOW(3),'v62'),
  ('gov.account.enable','账号启用','gov','account','enable','P-OP-11','/v1/admin/govern/accounts/enable','L3','PUBLISHED',NOW(3),'v62'),
  ('gov.account.lock','账号锁定','gov','account','lock','P-OP-11','/v1/admin/govern/accounts/lock','L2','PUBLISHED',NOW(3),'v62'),
  ('gov.account.unlock','账号解锁','gov','account','unlock','P-OP-11','/v1/admin/govern/accounts/unlock','L2','PUBLISHED',NOW(3),'v62'),
  ('gov.account.resetpwd','账号重置密码','gov','account','resetpwd','P-OP-11','/v1/admin/govern/accounts/reset-password','L3','PUBLISHED',NOW(3),'v62'),
  ('gov.account.forcepwd','账号强制改密','gov','account','forcepwd','P-OP-11','/v1/admin/govern/accounts/force-password-change','L2','PUBLISHED',NOW(3),'v62'),
  ('gov.account.handover','账号离职交接','gov','account','handover','P-OP-11','/v1/admin/govern/accounts/handover','L3','PUBLISHED',NOW(3),'v62'),
  ('gov.account.detail','账号详情','gov','account','detail','P-OP-11','/v1/admin/govern/accounts/detail','L1','PUBLISHED',NOW(3),'v62'),
  ('gov.account.mfa','账号 MFA 开关','gov','account','mfa','P-OP-11','/v1/admin/govern/accounts/mfa','L3','PUBLISHED',NOW(3),'v62');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v62', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('gov.account.create','gov.account.edit','gov.account.disable',
                     'gov.account.enable','gov.account.lock','gov.account.unlock',
                     'gov.account.resetpwd','gov.account.forcepwd','gov.account.handover',
                     'gov.account.detail','gov.account.mfa')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
