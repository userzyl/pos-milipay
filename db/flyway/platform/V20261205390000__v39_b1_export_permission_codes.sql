-- V39：P2-14 B6a B1 页面导出槽位（渠道/号源/服务商/商户/直连）。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('channel.channel.export','渠道导出','channel','channel','export','P-OP-01','/v1/admin/channel/export','L2','PUBLISHED',NOW(3),'v39'),
  ('channel.source.export','号源导出','channel','source','export','P-OP-12','/v1/admin/source/export','L2','PUBLISHED',NOW(3),'v39'),
  ('sp.profile.export','服务商导出','sp','profile','export','P-OP-02','/v1/admin/sp/export','L2','PUBLISHED',NOW(3),'v39'),
  ('merchant.profile.export','商户导出','merchant','profile','export','P-OP-03','/v1/admin/mch/export','L2','PUBLISHED',NOW(3),'v39'),
  ('merchant.direct.export','直连商户导出','merchant','direct','export','P-OP-04','/v1/admin/dm/export','L2','PUBLISHED',NOW(3),'v39')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v39', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN ('channel.channel.export','channel.source.export','sp.profile.export',
                     'merchant.profile.export','merchant.direct.export')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
