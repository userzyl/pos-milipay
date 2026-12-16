-- V24：P2-14 B3a 服务商端 P-SP-02/03/05/10 一码一 operation。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('sp.merchant.read','服务商商户分页','sp','merchant','read','P-SP-02','/v1/partner/merchants','L1','PUBLISHED',NOW(3),'v24'),
  ('sp.merchant.detail','服务商商户详情','sp','merchant','detail','P-SP-02','/v1/partner/merchants/detail','L1','PUBLISHED',NOW(3),'v24'),
  ('sp.merchant.apply','服务商代进件','sp','merchant','apply','P-SP-02','/v1/partner/merchants/apply','L2','PUBLISHED',NOW(3),'v24'),
  ('sp.source.read','服务商号源列表','sp','source','read','P-SP-03','/v1/partner/sources','L1','PUBLISHED',NOW(3),'v24'),
  ('sp.source.detail','服务商号源详情','sp','source','detail','P-SP-03','/v1/partner/sources/detail','L1','PUBLISHED',NOW(3),'v24'),
  ('sp.agent.read','代理列表','sp','agent','read','P-SP-05','/v1/partner/agents','L1','PUBLISHED',NOW(3),'v24'),
  ('sp.agent.create','代理新增','sp','agent','create','P-SP-05','/v1/partner/agents','L2','PUBLISHED',NOW(3),'v24'),
  ('sp.agent.status','代理启停','sp','agent','status','P-SP-05','/v1/partner/agents/status','L2','PUBLISHED',NOW(3),'v24'),
  ('sp.profile.self.read','服务商档案自查','sp','profile','self_read','P-SP-10','/v1/partner/profile','L1','PUBLISHED',NOW(3),'v24'),
  ('sp.profile.update','服务商档案编辑','sp','profile','update','P-SP-10','/v1/partner/profile','L2','PUBLISHED',NOW(3),'v24')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v24', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN (
    'sp.merchant.read','sp.merchant.detail','sp.merchant.apply','sp.source.read',
    'sp.source.detail','sp.agent.read','sp.agent.create','sp.agent.status','sp.profile.self.read','sp.profile.update')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
