-- V42：P2-14 B6c 商户交易导出、结算单下载。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('mch.trade.export','商户交易导出','mch','trade','export','P-MC-02','/v1/mch/trades/export','L2','PUBLISHED',NOW(3),'v42'),
  ('mch.settlement.download','商户结算单下载','mch','settlement','download','P-MC-04','/v1/mch/settlements/{settleNo}/download','L1','PUBLISHED',NOW(3),'v42'),
  ('mch.export.task.read','商户导出任务状态','mch','export','task_read','P-MC-02','/v1/mch/export/{exportNo}','L1','PUBLISHED',NOW(3),'v42'),
  ('mch.export.task.download','商户导出下载','mch','export','task_download','P-MC-02','/v1/mch/export/{exportNo}/download','L2','PUBLISHED',NOW(3),'v42')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v42', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN ('mch.trade.export','mch.settlement.download','mch.export.task.read','mch.export.task.download')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
