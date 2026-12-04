-- Staging/local only seed for P2-01 smoke. Do not use the noop password in production.
-- Formal environments must create accounts through the onboarding flow with bcrypt hashes.

INSERT INTO tenant_lease
  (tenant_id, tenant_type, isolation_level, status, arrears_amount,
   lease_start, lease_end, last_change_reason, created_by)
VALUES
  ('0', 'PLATFORM', 'T0', 'ACTIVE', 0, NOW(3), NULL, 'staging seed', 'seed');

INSERT INTO sys_user
  (user_no, tenant_id, owner_type, owner_no, login_name, mobile_cipher, mobile_mask,
   password_hash, status, pwd_must_change, password_changed_at, token_version, first_login_at, created_by)
VALUES
  ('U0001', '0', 'PLATFORM', '0', 'admin', NULL, NULL,
   '{noop}ChangeMe123!', 'ACTIVE', 0, NOW(3), 1, NOW(3), 'seed');

INSERT INTO role
  (role_code, role_name, tenant_id, owner_type, builtin, status, remark, created_by)
VALUES
  ('ADMIN', '平台管理员', '0', 'PLATFORM', 1, 'ACTIVE', 'staging seed', 'seed');

INSERT INTO user_role (tenant_id, user_id, role_id, is_primary, granted_by)
SELECT '0', 'U0001', id, 1, 'seed' FROM role WHERE tenant_id = '0' AND role_code = 'ADMIN';

INSERT INTO permission_code
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('trade.order.read', '查看交易', 'trade', 'order', 'read', 'P-OP-06', '/v1/trade/list', 'L1', 'PUBLISHED', NOW(3), 'seed'),
  ('finance.settlement.read', '查看结算', 'finance', 'settlement', 'read', 'P-OP-07', '/v1/admin/finance/settlements', 'L1', 'PUBLISHED', NOW(3), 'seed'),
  ('merchant.profile.read', '查看商户', 'merchant', 'profile', 'read', 'P-OP-03', '/v1/admin/mch/query', 'L1', 'PUBLISHED', NOW(3), 'seed'),
  ('gov.config.read', '查看配置', 'gov', 'config', 'read', 'P-OP-11', '/v1/admin/config', 'L1', 'PUBLISHED', NOW(3), 'seed'),
  ('ticket.write', '处理工单', 'ticket', 'ticket', 'write', 'P-SP-09', '/v1/admin/tickets', 'L1', 'PUBLISHED', NOW(3), 'seed');

INSERT INTO role_permission (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, p.perm_code, 'seed', NOW(3)
FROM role r
JOIN permission_code p ON p.perm_code IN
  ('trade.order.read', 'finance.settlement.read', 'merchant.profile.read', 'gov.config.read', 'ticket.write')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
