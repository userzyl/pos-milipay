-- Q-19: login resolves tenant by an explicit tenant_code instead of guessing from a unique login_name.
ALTER TABLE tenant_lease ADD COLUMN tenant_code VARCHAR(32) NULL AFTER tenant_id;
UPDATE tenant_lease
SET tenant_code = CASE WHEN tenant_id = '0' THEN 'PLATFORM' ELSE CONCAT('T_', tenant_id) END
WHERE tenant_code IS NULL;
ALTER TABLE tenant_lease
  MODIFY tenant_code VARCHAR(32) NOT NULL COMMENT '租户登录编码（全局唯一）',
  ADD UNIQUE KEY uk_tenant_code (tenant_code);
