-- V89（P-D3）：微信进件接口族配置、轮询任务登记、提交权限码。
--
-- 回滚：
--   DELETE FROM channel_api_config WHERE channel_code='WXPAY'
--     AND scene_code IN ('APPLYMENT_SUBMIT','APPLYMENT_QUERY_ID','APPLYMENT_QUERY_CODE','MEDIA_UPLOAD');
--   DELETE FROM job_definition WHERE job_code='T-APPLYMENT-POLL';
--   删除 merchant.applyment.submit 权限码及授予。

INSERT INTO `channel_api_config`
  (`channel_code`, `scene_code`, `mode`, `api_path`, `http_method`, `content_type`, `status`, `remark`)
VALUES
  ('WXPAY', 'APPLYMENT_SUBMIT',     'DIRECT', '/v3/applyment4sub/applyment/', 'POST', 'application/json', 'ENABLED', '服务商提交特约商户进件'),
  ('WXPAY', 'APPLYMENT_QUERY_ID',   'DIRECT', '/v3/applyment4sub/applyment/applyment_id/{applyment_id}', 'GET', 'application/json', 'ENABLED', '按渠道申请单号查询进件'),
  ('WXPAY', 'APPLYMENT_QUERY_CODE', 'DIRECT', '/v3/applyment4sub/applyment/business_code/{business_code}', 'GET', 'application/json', 'ENABLED', '按业务编号查询进件')
ON DUPLICATE KEY UPDATE `api_path` = VALUES(`api_path`), `remark` = VALUES(`remark`);

INSERT INTO `job_definition`
  (`job_code`, `job_name`, `category`, `financial`, `dimension`, `cron_expr`,
   `timeout_seconds`, `retry_times`, `retry_backoff_seconds`,
   `alarm_group`, `handbook_url`, `owner`, `status`, `remark`, `created_by`)
VALUES
  ('T-APPLYMENT-POLL', '进件回执轮询', 'MAINT', 0, 'SINGLE', '0 */10 * * * ?',
   600, 2, 60, 'ops-oncall', '/docs/ops/T-APPLYMENT-POLL.md', 'ops',
   'ENABLED', 'P-D3 进件回执轮询与一致性巡检', 'v89')
ON DUPLICATE KEY UPDATE `status` = VALUES(`status`), `remark` = VALUES(`remark`);

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('merchant.applyment.submit','向渠道提交进件','merchant','applyment','submit','P-OP-03','/v1/admin/mch/applyment','L3','PUBLISHED',NOW(3),'v89');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, 'merchant.applyment.submit', 'v89', NOW(3)
FROM `role` r
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
