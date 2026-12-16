-- V32：B4b 动作补齐（P-MC-03 退款审核/执行、P-MC-05 下载、P-MC-07/08/09/10 动作）。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('mch.refund.approve','商户退款审核','mch','refund','approve','P-MC-03','/v1/mch/refunds/approve','L2','PUBLISHED',NOW(3),'v32'),
  ('mch.refund.execute','商户退款执行','mch','refund','execute','P-MC-03','/v1/mch/refunds/execute','L2','PUBLISHED',NOW(3),'v32'),
  ('mch.recon.download','商户对账单下载','mch','recon','download','P-MC-05','/v1/mch/recon/batches/download','L1','PUBLISHED',NOW(3),'v32'),
  ('mch.store.status','商户门店停用','mch','store','status','P-MC-07','/v1/mch/stores/status','L2','PUBLISHED',NOW(3),'v32'),
  ('mch.terminal.unbind','商户终端解绑','mch','terminal','unbind','P-MC-08','/v1/mch/terminals/unbind','L2','PUBLISHED',NOW(3),'v32'),
  ('mch.app.rotate','商户应用密钥轮换','mch','app','rotate','P-MC-09','/v1/mch/apps/rotate','L2','PUBLISHED',NOW(3),'v32'),
  ('mch.app.status','商户应用停用','mch','app','status','P-MC-09','/v1/mch/apps/status','L2','PUBLISHED',NOW(3),'v32'),
  ('mch.staff.create','商户员工新增','mch','staff','create','P-MC-10','/v1/mch/staff','L2','PUBLISHED',NOW(3),'v32'),
  ('mch.staff.role','商户员工改角色','mch','staff','role','P-MC-10','/v1/mch/staff/role','L2','PUBLISHED',NOW(3),'v32'),
  ('mch.staff.status','商户员工停用','mch','staff','status','P-MC-10','/v1/mch/staff/status','L2','PUBLISHED',NOW(3),'v32')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v32', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN (
    'mch.refund.approve','mch.refund.execute','mch.recon.download','mch.store.status',
    'mch.terminal.unbind','mch.app.rotate','mch.app.status','mch.staff.create',
    'mch.staff.role','mch.staff.status')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
