-- V30：P2-14 B4a 商户端 P-MC-01/02/04/06/12 一码一 operation。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('mch.home.read','商户首页聚合','mch','home','read','P-MC-01','/v1/mch/home','L1','PUBLISHED',NOW(3),'v30'),
  ('mch.trade.read','商户交易分页','mch','trade','read','P-MC-02','/v1/mch/trades','L1','PUBLISHED',NOW(3),'v30'),
  ('mch.trade.detail','商户交易详情','mch','trade','detail','P-MC-02','/v1/mch/trades/detail','L1','PUBLISHED',NOW(3),'v30'),
  ('mch.settlement.read','商户结算列表','mch','settlement','read','P-MC-04','/v1/mch/settlements','L1','PUBLISHED',NOW(3),'v30'),
  ('mch.settlement.detail','商户结算详情','mch','settlement','detail','P-MC-04','/v1/mch/settlements/detail','L1','PUBLISHED',NOW(3),'v30'),
  ('mch.invoice.read','商户发票列表','mch','invoice','read','P-MC-06','/v1/mch/invoices','L1','PUBLISHED',NOW(3),'v30'),
  ('mch.invoice.detail','商户发票详情','mch','invoice','detail','P-MC-06','/v1/mch/invoices/detail','L1','PUBLISHED',NOW(3),'v30'),
  ('mch.invoice.apply','商户发票申请','mch','invoice','apply','P-MC-06','/v1/mch/invoices','L2','PUBLISHED',NOW(3),'v30'),
  ('mch.profile.read','商户档案查看','mch','profile','read','P-MC-12','/v1/mch/profile','L1','PUBLISHED',NOW(3),'v30'),
  ('mch.profile.update','商户档案编辑','mch','profile','update','P-MC-12','/v1/mch/profile','L2','PUBLISHED',NOW(3),'v30')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v30', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN (
    'mch.home.read','mch.trade.read','mch.trade.detail','mch.settlement.read',
    'mch.settlement.detail','mch.invoice.read','mch.invoice.detail','mch.invoice.apply',
    'mch.profile.read','mch.profile.update')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
