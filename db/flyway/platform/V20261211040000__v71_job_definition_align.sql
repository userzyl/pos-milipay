-- V71（M07）：任务登记对齐——补 3 个已有执行器的 jobCode。
--
-- T-SETTLE-PAYIN / T-GUARANTEE-COMPENSATE / T-KYC-REVIEW 已有实现但登记表缺行，
-- 导致被 V67 误判"无执行器"。补行后保持 ENABLED。
-- T-20 仍保持 DISABLED（F04 失败单退款完成前不启用）。

INSERT INTO `job_definition`
  (`job_code`, `job_name`, `category`, `financial`, `dimension`, `cron_expr`,
   `timeout_seconds`, `retry_times`, `retry_backoff_seconds`,
   `alarm_group`, `handbook_url`, `owner`, `status`, `remark`, `created_by`)
VALUES
  ('T-SETTLE-PAYIN', '结算入账', 'FUND', 1, 'CHANNEL', '0 30 2 * * ?',
   600, 2, 60, 'fund-oncall', '/docs/ops/T-SETTLE-PAYIN.md', 'finance',
   'ENABLED', 'M07 补登记（已有执行器）', 'v71'),
  ('T-GUARANTEE-COMPENSATE', '保证金抵扣', 'FUND', 1, 'CHANNEL', '0 10 2 * * ?',
   600, 2, 60, 'fund-oncall', '/docs/ops/T-GUARANTEE-COMPENSATE.md', 'finance',
   'ENABLED', 'M07 补登记（已有执行器）', 'v71'),
  ('T-KYC-REVIEW', '资质审核', 'MAINT', 0, 'SINGLE', '0 0 9 * * ?',
   600, 1, 60, 'ops-oncall', '/docs/ops/T-KYC-REVIEW.md', 'ops',
   'ENABLED', 'M07 补登记（已有执行器）', 'v71')
ON DUPLICATE KEY UPDATE `status` = VALUES(`status`), `remark` = VALUES(`remark`);
