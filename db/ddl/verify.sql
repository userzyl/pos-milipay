-- DDL / Flyway 验证查询（只读）。针对本地空库迁移后的结果。
SELECT 'logical_table_names' AS check_item, COUNT(DISTINCT table_name) AS value
FROM information_schema.tables
WHERE table_schema IN ('mili_pay_platform','mili_pay_tenant','mili_pay_summary','mili_pay_archive','mili_pay_sandbox')
  AND table_name <> 'flyway_schema_history';

SELECT 'physical_tables' AS check_item, table_schema, COUNT(*) AS value
FROM information_schema.tables
WHERE table_schema IN ('mili_pay_platform','mili_pay_tenant','mili_pay_summary','mili_pay_archive','mili_pay_sandbox')
  AND table_name <> 'flyway_schema_history'
GROUP BY table_schema
ORDER BY table_schema;

SELECT 'flyway_history_rows' AS check_item, table_schema, COUNT(*) AS value
FROM (
  SELECT 'mili_pay_platform' AS table_schema, COUNT(*) AS cnt FROM mili_pay_platform.flyway_schema_history
  UNION ALL SELECT 'mili_pay_tenant', COUNT(*) FROM mili_pay_tenant.flyway_schema_history
  UNION ALL SELECT 'mili_pay_summary', COUNT(*) FROM mili_pay_summary.flyway_schema_history
  UNION ALL SELECT 'mili_pay_archive', COUNT(*) FROM mili_pay_archive.flyway_schema_history
  UNION ALL SELECT 'mili_pay_sandbox', COUNT(*) FROM mili_pay_sandbox.flyway_schema_history
) x
GROUP BY table_schema;

SELECT 'columns' AS check_item, table_schema, COUNT(*) AS value
FROM information_schema.columns
WHERE table_schema IN ('mili_pay_platform','mili_pay_tenant','mili_pay_summary','mili_pay_archive','mili_pay_sandbox')
  AND table_name <> 'flyway_schema_history'
GROUP BY table_schema
ORDER BY table_schema;

-- P0-1：5 张分区表主键必须包含分区键
SELECT 'P0-1_pk_columns' AS check_item, table_schema, table_name,
       GROUP_CONCAT(column_name ORDER BY seq_in_index) AS pk_columns
FROM information_schema.statistics
WHERE table_schema = 'mili_pay_platform'
  AND index_name = 'PRIMARY'
  AND table_name IN ('pay_order','account_flow','recon_detail','api_log','rpt_trade_daily')
GROUP BY table_schema, table_name
ORDER BY table_name;

-- 修正：rpt_trade_daily 在 summary 库
SELECT 'P0-1_rpt_pk' AS check_item, table_schema, table_name,
       GROUP_CONCAT(column_name ORDER BY seq_in_index) AS pk_columns
FROM information_schema.statistics
WHERE table_schema = 'mili_pay_summary' AND table_name = 'rpt_trade_daily' AND index_name = 'PRIMARY'
GROUP BY table_schema, table_name;

-- P0-2：account_flow 唯一键必须包含 created_at
SELECT 'P0-2_account_flow_unique' AS check_item, index_name,
       GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns_in_index
FROM information_schema.statistics
WHERE table_schema = 'mili_pay_platform' AND table_name = 'account_flow' AND non_unique = 0
GROUP BY index_name;

-- P0-3：recon_detail 分区列是否存在、是否有唯一键
SELECT 'P0-3_recon_detail_partition_col' AS check_item, column_name, column_type
FROM information_schema.columns
WHERE table_schema = 'mili_pay_platform' AND table_name = 'recon_detail' AND column_name = 'settle_date';

SELECT 'P0-3_recon_detail_unique' AS check_item, index_name,
       GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns_in_index
FROM information_schema.statistics
WHERE table_schema = 'mili_pay_platform' AND table_name = 'recon_detail' AND non_unique = 0
GROUP BY index_name;

-- P0-4：chargeback_case / purge_progress 索引引用的 status 列必须存在
SELECT 'P0-4_status_columns' AS check_item, table_schema, table_name, column_name, column_type
FROM information_schema.columns
WHERE (table_schema = 'mili_pay_platform' AND table_name = 'chargeback_case' AND column_name = 'status')
   OR (table_schema = 'mili_pay_tenant' AND table_name = 'purge_progress' AND column_name = 'status');

SELECT 'P0-4_indexes' AS check_item, table_schema, table_name, index_name,
       GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns_in_index
FROM information_schema.statistics
WHERE (table_schema = 'mili_pay_platform' AND table_name = 'chargeback_case')
   OR (table_schema = 'mili_pay_tenant' AND table_name = 'purge_progress')
GROUP BY table_schema, table_name, index_name
ORDER BY table_schema, table_name, index_name;

-- P0-5：业务版本列与乐观锁 version 分离
SELECT 'P0-5_version_columns' AS check_item, table_name, column_name, column_type
FROM information_schema.columns
WHERE table_schema = 'mili_pay_tenant'
  AND table_name IN ('sp_contract','profit_rule')
  AND column_name IN ('version','contract_version','rule_version')
ORDER BY table_name, column_name;

-- P1：recon_diff.owner 可空
SELECT 'P1_recon_diff_owner' AS check_item, table_name, column_name, is_nullable
FROM information_schema.columns
WHERE table_schema = 'mili_pay_platform' AND table_name = 'recon_diff' AND column_name = 'owner';

-- P1：sms_code tenant_id 与唯一键
SELECT 'P1_sms_code_tenant' AS check_item, table_name, column_name, is_nullable
FROM information_schema.columns
WHERE table_schema = 'mili_pay_tenant' AND table_name = 'sms_code' AND column_name = 'tenant_id';

SELECT 'P1_sms_code_unique' AS check_item, index_name,
       GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns_in_index
FROM information_schema.statistics
WHERE table_schema = 'mili_pay_tenant' AND table_name = 'sms_code' AND non_unique = 0
GROUP BY index_name;

-- P1：webhook_delivery delivery_no 唯一键
SELECT 'P1_webhook_delivery_unique' AS check_item, index_name,
       GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns_in_index
FROM information_schema.statistics
WHERE table_schema = 'mili_pay_tenant' AND table_name = 'webhook_delivery' AND non_unique = 0
GROUP BY index_name;

-- P1：settlement_account 盲索引
SELECT 'P1_settlement_account_blind_index' AS check_item, index_name,
       GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns_in_index
FROM information_schema.statistics
WHERE table_schema = 'mili_pay_tenant' AND table_name = 'settlement_account'
GROUP BY index_name;

-- 索引数 > 5 的表（P1 收敛对象）
SELECT 'indexes_over_5' AS check_item, table_schema, table_name, COUNT(DISTINCT index_name) AS index_cnt
FROM information_schema.statistics
WHERE table_schema IN ('mili_pay_platform','mili_pay_tenant','mili_pay_summary')
  AND table_name <> 'flyway_schema_history'
GROUP BY table_schema, table_name
HAVING COUNT(DISTINCT index_name) > 5
ORDER BY index_cnt DESC, table_name;
