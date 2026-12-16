-- V106（S02 验收收口 / 09 清单 §9.2、37 号报告 §5）：
--   ① route_rule / route_weight 版本化不新增列——version(VARCHAR(16), uk_1 含 version) 与
--      effective_from(DATETIME(3) NOT NULL) 自 V20261204100200__v2_channel_route.sql 起已存在，
--      本轮直接复用；写入侧改为"新版本写入"（RouteAdminServiceImpl），决策侧按
--      effective_from<=now 取每 key 最新生效行（RouteEngineServiceImpl）。历史行为不变。
--   ② 自动降级（T-39）阈值/窗口走 sys_config 分层配置（ENV 为平台默认，租户可覆盖，
--      PlatformConfigApi 读取）：失败率阈值（基点）与统计窗口（近 N 笔）。
--   ③ T-39「路由自动降级巡检」登记（job_definition 不可删改，§15.4.2）；执行器在
--      pay-route 模块（pay.route.enabled=true 装配），与 T-31 同一"任务定义/执行器同模块"模式。

INSERT INTO `sys_config`
  (`config_key`, `layer`, `owner_key`, `value_json`, `value_type`, `version`,
   `effective_from`, `status`, `updated_by`, `created_at`, `updated_at`)
VALUES
  ('route.auto_degrade_fail_rate_bp', 'ENV', '*', '3000', 'INT', 1, NULL, 'ACTIVE', 'v106', NOW(3), NOW(3)),
  ('route.auto_degrade_window_count', 'ENV', '*', '20', 'INT', 1, NULL, 'ACTIVE', 'v106', NOW(3), NOW(3))
ON DUPLICATE KEY UPDATE
  `value_json` = VALUES(`value_json`),
  `value_type` = VALUES(`value_type`),
  `status` = 'ACTIVE',
  `updated_by` = 'v106',
  `updated_at` = NOW(3);

INSERT INTO `job_definition`
  (`job_code`, `job_name`, `category`, `financial`, `dimension`, `cron_expr`,
   `alarm_group`, `handbook_url`, `status`, `created_by`)
VALUES
  ('T-39', '路由自动降级巡检', 'ALERT', 0, 'SINGLE', '0 */5 * * * ?', 'ops-oncall',
   '/docs/ops/T-39.md', 'ENABLED', 'v106');
