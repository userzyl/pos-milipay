-- V102（S04）：资质到期任务登记 + 资质/进件资料权限码。
--
-- ① T-QUALIFICATION-EXPIRE：资质到期巡检（09 §9.4 ⑤）——扫描 30/7 天到期资质告警、
--    到期资质置 EXPIRED。执行器：pay-merchant MerchantQualificationExpireJobExecutor。
--    xxl-job 注册行由后续簇统一处理，此处只登记 job_definition。
-- ② 权限码：资质台账读/写（商户详情展示与录入）、进件资料补录（W18 数据源）。
--
-- 回滚：
--   DELETE FROM job_definition WHERE job_code='T-QUALIFICATION-EXPIRE';
--   删除 merchant.qualification.read / merchant.qualification.write /
--     merchant.applyment.profile 权限码及授予。

INSERT INTO `job_definition`
  (`job_code`, `job_name`, `category`, `financial`, `dimension`, `cron_expr`,
   `timeout_seconds`, `retry_times`, `retry_backoff_seconds`,
   `alarm_group`, `handbook_url`, `owner`, `status`, `remark`, `created_by`)
VALUES
  ('T-QUALIFICATION-EXPIRE', '资质到期巡检', 'MAINT', 0, 'SINGLE', '0 0 3 * * ?',
   600, 2, 60, 'ops-oncall', '/docs/ops/T-QUALIFICATION-EXPIRE.md', 'ops',
   'ENABLED', 'S04 资质台账到期巡检：30/7 天预警，到期置 EXPIRED', 'v102')
ON DUPLICATE KEY UPDATE `status` = VALUES(`status`), `remark` = VALUES(`remark`);

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('merchant.qualification.read','商户资质台账查询','merchant','qualification','read','P-OP-03','/v1/admin/mch/qualifications','L1','PUBLISHED',NOW(3),'v102'),
  ('merchant.qualification.write','商户资质台账登记/换证','merchant','qualification','write','P-OP-03','/v1/admin/mch/qualifications','L2','PUBLISHED',NOW(3),'v102'),
  ('merchant.applyment.profile','进件资料补录（W18 数据源）','merchant','applyment','profile','P-OP-03','/v1/admin/mch/applyment/profile','L2','PUBLISHED',NOW(3),'v102');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, p.perm_code, 'v102', NOW(3)
FROM `role` r
JOIN (SELECT 'merchant.qualification.read' AS perm_code
      UNION SELECT 'merchant.qualification.write'
      UNION SELECT 'merchant.applyment.profile') p
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
