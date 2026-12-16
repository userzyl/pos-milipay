-- V25：P2-14 Batch 3a 动作补齐（P-SP-02 审核/变更、P-SP-05 推广员、P-SP-10 提交审核）。
-- 已应用的 V24 不改；新接口一码一 operation，避免权限码复用。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('sp.merchant.review','服务商审核进件','sp','merchant','review','P-SP-02','/v1/partner/merchants/review','L2','PUBLISHED',NOW(3),'v25'),
  ('sp.merchant.change','服务商商户变更','sp','merchant','change','P-SP-02','/v1/partner/merchants/change','L2','PUBLISHED',NOW(3),'v25'),
  ('sp.promoter.read','推广员列表','sp','promoter','read','P-SP-05','/v1/partner/promoters','L1','PUBLISHED',NOW(3),'v25'),
  ('sp.promoter.create','推广员新增','sp','promoter','create','P-SP-05','/v1/partner/promoters','L2','PUBLISHED',NOW(3),'v25'),
  ('sp.promoter.status','推广员启停','sp','promoter','status','P-SP-05','/v1/partner/promoters/status','L2','PUBLISHED',NOW(3),'v25'),
  ('sp.promoter.relation.read','推广员归属关系','sp','promoter','relation.read','P-SP-05','/v1/partner/promoters/relations','L1','PUBLISHED',NOW(3),'v25'),
  ('sp.profile.submit','服务商档案提交审核','sp','profile','submit','P-SP-10','/v1/partner/profile/submit','L2','PUBLISHED',NOW(3),'v25')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v25', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN (
    'sp.merchant.review','sp.merchant.change','sp.promoter.read','sp.promoter.create',
    'sp.promoter.status','sp.promoter.relation.read','sp.profile.submit')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
