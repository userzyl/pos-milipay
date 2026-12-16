-- V29：直连商户渠道接入配置权限码（channel.secret.read / channel.secret.write）。
-- 背景：直连渠道配置含 AppID / 密钥 / 证书，读取与写入必须单独授权，
--       不能随「直连商户详情」一起下发。一码一接口（03 §8.1 门禁 2）。
-- 回滚：删除本文件新增的 permission_code / role_permission 行。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('channel.secret.read','直连渠道凭据读取','channel','secret','read','P-OP-04','/v1/admin/dm/channel-config','L1','PUBLISHED',NOW(3),'v29'),
  ('channel.secret.write','直连渠道凭据写入','channel','secret','write','P-OP-04','/v1/admin/dm/channel-config','L2','PUBLISHED',NOW(3),'v29')
ON DUPLICATE KEY UPDATE `perm_name` = VALUES(`perm_name`);

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v29', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('channel.secret.read', 'channel.secret.write')
WHERE r.role_code = 'ADMIN' AND r.tenant_id = '0';
