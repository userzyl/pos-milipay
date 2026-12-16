-- v24：服务商/商户端补齐页面的权限码（§5.6.3 / §6.9 / §6.12 / §4.13.3 / §18.1）。
-- 只新增权限码与平台 ADMIN 授权；租户角色按各自管理员授予，不在迁移里越权下发平台专属能力。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('sp.staff.read','服务商子账号查询','sp','staff','read','P-SP-15','/v1/partner/staff','L1','PUBLISHED',NOW(3),'v24'),
  ('sp.staff.create','服务商子账号新建','sp','staff','create','P-SP-15','/v1/partner/staff','L2','PUBLISHED',NOW(3),'v24'),
  ('sp.staff.role','服务商子账号改角色','sp','staff','role','P-SP-15','/v1/partner/staff/role','L2','PUBLISHED',NOW(3),'v24'),
  ('sp.staff.status','服务商子账号启停','sp','staff','status','P-SP-15','/v1/partner/staff/status','L2','PUBLISHED',NOW(3),'v24'),
  ('sp.qualification.read','服务商查看商户资质','sp','qualification','read','P-SP-12','/v1/partner/qualifications','L1','PUBLISHED',NOW(3),'v24'),
  ('sp.channelauth.read','服务商查看渠道授权状态','sp','channelauth','read','P-SP-16','/v1/partner/channel-auth','L1','PUBLISHED',NOW(3),'v24'),
  ('mch.risk.read','商户查看风险处置','mch','risk','read','P-MC-15','/v1/mch/risk/dispositions','L1','PUBLISHED',NOW(3),'v24')
ON DUPLICATE KEY UPDATE `perm_name` = VALUES(`perm_name`);

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v24', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('sp.staff.read','sp.staff.create','sp.staff.role','sp.staff.status',
                     'sp.qualification.read','sp.channelauth.read','mch.risk.read')
WHERE r.role_code = 'ADMIN' AND r.tenant_id = '0';
