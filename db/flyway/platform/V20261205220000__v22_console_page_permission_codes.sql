-- V22：P2-14 页面列表/详情/下拉一码一 operation。
-- 新增码只授予平台 ADMIN；页面引用按 01/08 §11，api_ref 与代码注解一致。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('channel.channel.detail','渠道详情查看','channel','channel','detail','P-OP-01','/v1/admin/channel/detail','L1','PUBLISHED',NOW(3),'v22'),
  ('channel.channel.options','渠道下拉选项','channel','channel','options','P-OP-01','/v1/admin/channel/options','L1','PUBLISHED',NOW(3),'v22'),
  ('channel.source.detail','号源详情查看','channel','source','detail','P-OP-12','/v1/admin/source/detail','L1','PUBLISHED',NOW(3),'v22'),
  ('channel.source.options','号源下拉选项','channel','source','options','P-OP-12','/v1/admin/source/options','L1','PUBLISHED',NOW(3),'v22'),
  ('merchant.profile.page','商户分页查询','merchant','profile','page','P-OP-03','/v1/admin/mch/page','L1','PUBLISHED',NOW(3),'v22'),
  ('sp.profile.read','服务商列表查看','sp','profile','read','P-OP-02','/v1/admin/sp','L1','PUBLISHED',NOW(3),'v22'),
  ('sp.profile.detail','服务商详情查看','sp','profile','detail','P-OP-02','/v1/admin/sp/detail','L1','PUBLISHED',NOW(3),'v22'),
  ('merchant.direct.read','直连商户列表查看','merchant','direct','read','P-OP-04','/v1/admin/dm','L1','PUBLISHED',NOW(3),'v22'),
  ('merchant.direct.detail','直连商户详情查看','merchant','direct','detail','P-OP-04','/v1/admin/dm/detail','L1','PUBLISHED',NOW(3),'v22')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v22', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN (
    'channel.channel.detail','channel.channel.options','channel.source.detail',
    'channel.source.options','merchant.profile.page','sp.profile.read','sp.profile.detail',
    'merchant.direct.read','merchant.direct.detail')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
