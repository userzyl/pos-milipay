-- V34：B5 P-DM-02 退款申请、P-DM-05 提交审核 action。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('dm.refund.apply','直连退款申请','dm','refund','apply','P-DM-02','/v1/dm/refunds','L2','PUBLISHED',NOW(3),'v34'),
  ('dm.profile.submit','直连档案提交审核','dm','profile','submit','P-DM-05','/v1/dm/profile/submit','L2','PUBLISHED',NOW(3),'v34')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v34', NOW(3)
FROM `role` r
JOIN `permission_code` p ON p.perm_code IN ('dm.refund.apply','dm.profile.submit')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
