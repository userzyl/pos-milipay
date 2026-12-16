-- V113：F15 支付宝授权令牌端点权限码一码一接口拆分。
-- 背景：权限快照门禁 CODE_MULTI_OPERATION（03 §8.1 门禁 2）。
-- 回滚：删除本文件新增的 permission_code / role_permission 行。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('channel.authtoken.request','支付宝授权发起','channel','authtoken','request','P-OP-17','/v1/admin/channel-auth/request','L2','PUBLISHED',NOW(3),'v113'),
  ('channel.authtoken.complete','支付宝授权回调登记','channel','authtoken','complete','P-OP-17','/v1/admin/channel-auth/{authRequestNo}/complete','L3','PUBLISHED',NOW(3),'v113'),
  ('channel.authtoken.exchange','支付宝授权令牌换取','channel','authtoken','exchange','P-OP-17','/v1/admin/channel-auth/{authRequestNo}/exchange','L3','PUBLISHED',NOW(3),'v113'),
  ('channel.authtoken.refresh','支付宝授权令牌刷新','channel','authtoken','refresh','P-OP-17','/v1/admin/channel-auth/refresh','L3','PUBLISHED',NOW(3),'v113'),
  ('channel.authtoken.revoke','支付宝授权令牌作废','channel','authtoken','revoke','P-OP-17','/v1/admin/channel-auth/revoke','L3','PUBLISHED',NOW(3),'v113'),
  ('channel.authtoken.read','支付宝授权状态查询','channel','authtoken','read','P-OP-17','/v1/admin/channel-auth/status','L1','PUBLISHED',NOW(3),'v113')
ON DUPLICATE KEY UPDATE `perm_name` = VALUES(`perm_name`);

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v113', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('channel.authtoken.request','channel.authtoken.complete',
     'channel.authtoken.exchange','channel.authtoken.refresh','channel.authtoken.revoke',
     'channel.authtoken.read')
WHERE r.role_code = 'ADMIN' AND r.tenant_id = '0';
