-- V73（F01）：对账差异双人复核阈值（平台默认 1000 元；租户可覆盖）。
-- 分层配置：ENV/* 为默认，TENANT/<tenant_id> 覆盖；读取见 PlatformConfigApi。

INSERT INTO `sys_config`
  (`config_key`, `layer`, `owner_key`, `value_json`, `value_type`, `version`,
   `effective_from`, `status`, `updated_by`, `created_at`, `updated_at`)
VALUES
  ('recon.dual_review_threshold_fen', 'ENV', '*', '100000', 'INT', 1,
   NULL, 'ACTIVE', 'v73', NOW(3), NOW(3))
ON DUPLICATE KEY UPDATE
  `value_json` = VALUES(`value_json`),
  `value_type` = VALUES(`value_type`),
  `status` = 'ACTIVE',
  `updated_by` = 'v73',
  `updated_at` = NOW(3);
