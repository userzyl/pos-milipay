-- V31：P2-14 B4b 商户端 P-MC-03/05/07/08/09/10/11 一码一 operation。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('mch.refund.read','商户退款列表','mch','refund','read','P-MC-03','/v1/mch/refunds','L1','PUBLISHED',NOW(3),'v31'),
  ('mch.refund.detail','商户退款详情','mch','refund','detail','P-MC-03','/v1/mch/refunds/detail','L1','PUBLISHED',NOW(3),'v31'),
  ('mch.refund.apply','商户发起退款','mch','refund','apply','P-MC-03','/v1/mch/refunds','L2','PUBLISHED',NOW(3),'v31'),
  ('mch.recon.read','商户对账批次','mch','recon','read','P-MC-05','/v1/mch/recon/batches','L1','PUBLISHED',NOW(3),'v31'),
  ('mch.recon.detail','商户对账详情','mch','recon','detail','P-MC-05','/v1/mch/recon/batches/detail','L1','PUBLISHED',NOW(3),'v31'),
  ('mch.store.read','商户门店列表','mch','store','read','P-MC-07','/v1/mch/stores','L1','PUBLISHED',NOW(3),'v31'),
  ('mch.store.write','商户门店维护','mch','store','write','P-MC-07','/v1/mch/stores','L2','PUBLISHED',NOW(3),'v31'),
  ('mch.terminal.read','商户终端列表','mch','terminal','read','P-MC-08','/v1/mch/terminals','L1','PUBLISHED',NOW(3),'v31'),
  ('mch.terminal.write','商户终端维护','mch','terminal','write','P-MC-08','/v1/mch/terminals','L2','PUBLISHED',NOW(3),'v31'),
  ('mch.app.read','商户应用列表','mch','app','read','P-MC-09','/v1/mch/apps','L1','PUBLISHED',NOW(3),'v31'),
  ('mch.app.write','商户应用维护','mch','app','write','P-MC-09','/v1/mch/apps','L2','PUBLISHED',NOW(3),'v31'),
  ('mch.staff.read','商户员工列表','mch','staff','read','P-MC-10','/v1/mch/staff','L1','PUBLISHED',NOW(3),'v31'),
  ('mch.ticket.read','商户工单列表','mch','ticket','read','P-MC-11','/v1/mch/tickets','L1','PUBLISHED',NOW(3),'v31'),
  ('mch.ticket.detail','商户工单详情','mch','ticket','detail','P-MC-11','/v1/mch/tickets/detail','L1','PUBLISHED',NOW(3),'v31'),
  ('mch.ticket.create','商户新建工单','mch','ticket','create','P-MC-11','/v1/mch/tickets','L2','PUBLISHED',NOW(3),'v31'),
  ('mch.ticket.reply','商户回复工单','mch','ticket','reply','P-MC-11','/v1/mch/tickets/reply','L2','PUBLISHED',NOW(3),'v31')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v31', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN (
    'mch.refund.read','mch.refund.detail','mch.refund.apply','mch.recon.read',
    'mch.recon.detail','mch.store.read','mch.store.write','mch.terminal.read',
    'mch.terminal.write','mch.app.read','mch.app.write','mch.staff.read',
    'mch.ticket.read','mch.ticket.detail','mch.ticket.create','mch.ticket.reply')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
