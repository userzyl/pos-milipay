-- V33：P2-14 B5 直连端 P-DM-01～05 一码一 operation。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('dm.home.read','直连首页聚合','dm','home','read','P-DM-01','/v1/dm/home','L1','PUBLISHED',NOW(3),'v33'),
  ('dm.trade.read','直连交易分页','dm','trade','read','P-DM-02','/v1/dm/trades','L1','PUBLISHED',NOW(3),'v33'),
  ('dm.trade.detail','直连交易详情','dm','trade','detail','P-DM-02','/v1/dm/trades/detail','L1','PUBLISHED',NOW(3),'v33'),
  ('dm.settlement.read','直连结算列表','dm','settlement','read','P-DM-03','/v1/dm/settlements','L1','PUBLISHED',NOW(3),'v33'),
  ('dm.settlement.detail','直连结算详情','dm','settlement','detail','P-DM-03','/v1/dm/settlements/detail','L1','PUBLISHED',NOW(3),'v33'),
  ('dm.app.read','直连应用列表','dm','app','read','P-DM-04','/v1/dm/apps','L1','PUBLISHED',NOW(3),'v33'),
  ('dm.app.create','直连应用创建','dm','app','create','P-DM-04','/v1/dm/apps','L2','PUBLISHED',NOW(3),'v33'),
  ('dm.app.rotate','直连应用轮换','dm','app','rotate','P-DM-04','/v1/dm/apps/rotate','L2','PUBLISHED',NOW(3),'v33'),
  ('dm.profile.read','直连档案查看','dm','profile','read','P-DM-05','/v1/dm/profile','L1','PUBLISHED',NOW(3),'v33'),
  ('dm.profile.update','直连档案编辑','dm','profile','update','P-DM-05','/v1/dm/profile','L2','PUBLISHED',NOW(3),'v33')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v33', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN (
    'dm.home.read','dm.trade.read','dm.trade.detail','dm.settlement.read',
    'dm.settlement.detail','dm.app.read','dm.app.create','dm.app.rotate',
    'dm.profile.read','dm.profile.update')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
