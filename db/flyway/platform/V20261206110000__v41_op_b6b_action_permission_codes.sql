-- V41：P2-14 B6b OP 页面审核/状态动作（渠道上下线、服务商审核、商户审核、租户注销）。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('channel.channel.status','渠道上下线','channel','channel','status','P-OP-01','/v1/admin/channel/status','L2','PUBLISHED',NOW(3),'v41'),
  ('sp.profile.review','服务商审核','sp','profile','review','P-OP-02','/v1/admin/sp/review','L3','PUBLISHED',NOW(3),'v41'),
  ('merchant.profile.review','商户审核','merchant','profile','review','P-OP-03','/v1/admin/mch/review','L3','PUBLISHED',NOW(3),'v41'),
  ('saas.tenant.close','租户注销','saas','tenant','close','P-OP-14','/v1/admin/govern/tenants/close','L3','PUBLISHED',NOW(3),'v41'),
  ('gov.approval.write','审批决定','gov','approval','write','P-OP-11','/v1/admin/govern/approvals/decide','L3','PUBLISHED',NOW(3),'v41')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v41', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN ('channel.channel.status','sp.profile.review',
                     'merchant.profile.review','saas.tenant.close','gov.approval.write')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
