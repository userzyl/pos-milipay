-- V26：P2-14 B3b 服务商端 P-SP-04/06/07/08/09 一码一 operation。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('sp.route.view','服务商路由可见','sp','route','view','P-SP-04','/v1/partner/route-view','L1','PUBLISHED',NOW(3),'v26'),
  ('sp.profit.read','服务商分润列表','sp','profit','read','P-SP-06','/v1/partner/profits','L1','PUBLISHED',NOW(3),'v26'),
  ('sp.profit.detail','服务商分润详情','sp','profit','detail','P-SP-06','/v1/partner/profits/detail','L1','PUBLISHED',NOW(3),'v26'),
  ('sp.settlement.read','服务商结算列表','sp','settlement','read','P-SP-07','/v1/partner/settlements','L1','PUBLISHED',NOW(3),'v26'),
  ('sp.settlement.detail','服务商结算详情','sp','settlement','detail','P-SP-07','/v1/partner/settlements/detail','L1','PUBLISHED',NOW(3),'v26'),
  ('sp.invoice.read','服务商发票列表','sp','invoice','read','P-SP-08','/v1/partner/invoices','L1','PUBLISHED',NOW(3),'v26'),
  ('sp.invoice.detail','服务商发票详情','sp','invoice','detail','P-SP-08','/v1/partner/invoices/detail','L1','PUBLISHED',NOW(3),'v26'),
  ('sp.invoice.apply','服务商发票申请','sp','invoice','apply','P-SP-08','/v1/partner/invoices','L2','PUBLISHED',NOW(3),'v26'),
  ('sp.ticket.read','服务商工单列表','sp','ticket','read','P-SP-09','/v1/partner/tickets','L1','PUBLISHED',NOW(3),'v26'),
  ('sp.ticket.detail','服务商工单详情','sp','ticket','detail','P-SP-09','/v1/partner/tickets/detail','L1','PUBLISHED',NOW(3),'v26'),
  ('sp.ticket.create','服务商新建工单','sp','ticket','create','P-SP-09','/v1/partner/tickets','L2','PUBLISHED',NOW(3),'v26')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v26', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN (
    'sp.route.view','sp.profit.read','sp.profit.detail','sp.settlement.read',
    'sp.settlement.detail','sp.invoice.read','sp.invoice.detail','sp.invoice.apply',
    'sp.ticket.read','sp.ticket.detail','sp.ticket.create')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
