-- V77（F06）：费率边界平台配置种子。
-- layer='ENV' 为平台默认；租户可覆盖（layer='TENANT'，owner_key=租户）。

INSERT INTO `sys_config`
  (`config_key`, `layer`, `owner_key`, `value_json`, `value_type`, `version`,
   `effective_from`, `status`, `updated_by`, `created_at`, `updated_at`)
VALUES
  ('rate.platform_retain_bp', 'ENV', '*', '5', 'INT', 1, NULL, 'ACTIVE', 'v77', NOW(3), NOW(3)),
  ('rate.self_adjust_step_bp', 'ENV', '*', '1', 'INT', 1, NULL, 'ACTIVE', 'v77', NOW(3), NOW(3))
ON DUPLICATE KEY UPDATE
  `value_json` = VALUES(`value_json`),
  `value_type` = VALUES(`value_type`),
  `status` = 'ACTIVE',
  `updated_by` = 'v77',
  `updated_at` = NOW(3);
