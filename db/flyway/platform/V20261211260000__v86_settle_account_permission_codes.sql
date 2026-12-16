-- V86（F09）：结算账户申请 / 复核 / 查询权限码登记（N-P2-6 一码一接口）。
-- 依据：定稿 §7.9；页面归属运营商户详情（结算账户区块）。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('settle.account.read','结算账户查询','settle','account','read','P-OP-12','/v1/admin/settle-account','L1','PUBLISHED',NOW(3),'v86'),
  ('settle.account.write','结算账户申请','settle','account','write','P-OP-12','/v1/admin/settle-account/apply','L3','PUBLISHED',NOW(3),'v86'),
  ('settle.account.review','结算账户复核','settle','account','review','P-OP-12','/v1/admin/settle-account/review','L3','PUBLISHED',NOW(3),'v86');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v86', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('settle.account.read','settle.account.write','settle.account.review')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
