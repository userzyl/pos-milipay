-- V20261213130000（v22_trade_settle）：交易记录管理面 / 拆单组 / 退款重试 /
-- 划付回单七要素与归档 / 每日余额巡检 / 发票审核状态机（需求 §9.3–§9.9、§10、§11）。
--
-- 回滚：
--   ALTER TABLE pay_order DROP INDEX idx_biz_no, DROP COLUMN biz_no;
--   ALTER TABLE abnormal_order DROP INDEX uk_abnormal_no, DROP COLUMN abnormal_no;
--   ALTER TABLE refund_order DROP COLUMN retry_count;
--   ALTER TABLE payout_receipt DROP COLUMN ...;
--   ALTER TABLE payout_order DROP COLUMN archive_status, DROP COLUMN archive_due_at;
--   DROP TABLE daily_balance_check;
--   ALTER TABLE invoice DROP COLUMN ...;

-- 1) 拆单/合单：支付单补业务组号（一个业务单 biz_no 下多张支付单）。
ALTER TABLE `pay_order`
  ADD COLUMN `biz_no` VARCHAR(64) NULL DEFAULT NULL
      COMMENT '拆单/合单业务组号；拆单时同一业务单下多张支付单共享' AFTER `biz_type`,
  ADD KEY `idx_biz_no` (`tenant_id`,`biz_no`);

-- 2) 异常池记录主键 abnormal_no（对客/对内部检索使用的稳定编号）。
ALTER TABLE `abnormal_order`
  ADD COLUMN `abnormal_no` VARCHAR(32) NULL DEFAULT NULL
      COMMENT '异常池记录号（AB+时间戳+随机）' AFTER `id`;

UPDATE `abnormal_order` SET `abnormal_no` = CONCAT('AB', `id`) WHERE `abnormal_no` IS NULL;

ALTER TABLE `abnormal_order`
  ADD UNIQUE KEY `uk_abnormal_no` (`abnormal_no`);

-- 3) 退款重试次数（渠道重试策略由渠道决定：微信/支付宝均沿用原退款单号）。
ALTER TABLE `refund_order`
  ADD COLUMN `retry_count` INT NOT NULL DEFAULT 0
      COMMENT '退款失败后按渠道要求重试次数' AFTER `manual_required`;

-- 4) 划付回单七要素：指令号/金额/收款户名/账号/状态/机构流水号/时间。
ALTER TABLE `payout_receipt`
  ADD COLUMN `receipt_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '机构回单号' AFTER `payout_no`,
  ADD COLUMN `instruction_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '回单上的指令号' AFTER `receipt_no`,
  ADD COLUMN `receipt_amount` BIGINT NULL DEFAULT NULL COMMENT '回单金额（分）' AFTER `instruction_no`,
  ADD COLUMN `payee_name` VARCHAR(128) NULL DEFAULT NULL COMMENT '回单收款户名' AFTER `receipt_amount`,
  ADD COLUMN `payee_account_no_mask` VARCHAR(64) NULL DEFAULT NULL COMMENT '回单收款账号（掩码）' AFTER `payee_name`,
  ADD COLUMN `receipt_status` VARCHAR(16) NULL DEFAULT NULL COMMENT '回单状态（SUCCESS/FAILED/UNKNOWN）' AFTER `payee_account_no_mask`,
  ADD COLUMN `institution_serial_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '机构流水号' AFTER `receipt_status`,
  ADD COLUMN `receipt_time` DATETIME(3) NULL DEFAULT NULL COMMENT '机构回单时间' AFTER `institution_serial_no`,
  ADD COLUMN `mismatch_fields` VARCHAR(256) NULL DEFAULT NULL COMMENT '七要素比对不一致项（逗号分隔）' AFTER `remark`;

-- 5) 划付归档（§10.7：指令、复核、回执、退票归档 5 年）。
ALTER TABLE `payout_order`
  ADD COLUMN `payee_name` VARCHAR(128) NULL DEFAULT NULL
      COMMENT '收款户名（回单七要素比对基准）' AFTER `payee_account_no`,
  ADD COLUMN `archive_status` VARCHAR(16) NOT NULL DEFAULT 'NONE'
      COMMENT '归档状态：NONE/PENDING/ARCHIVED' AFTER `manual_required`,
  ADD COLUMN `archive_due_at` DATETIME(3) NULL DEFAULT NULL
      COMMENT '归档到期时刻（付款成功 + 5 年）' AFTER `archive_status`;

-- 6) 每日余额巡检（§10.1：期初 + 入账 − 出账 − 冻结 = 期末）。
CREATE TABLE `daily_balance_check` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `check_no` VARCHAR(40) NOT NULL COMMENT '巡检记录号',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `check_date` DATE NOT NULL COMMENT '巡检业务日期',
  `account_no` VARCHAR(32) NOT NULL COMMENT '账户',
  `opening_fen` BIGINT NOT NULL DEFAULT 0 COMMENT '期初可用（分）',
  `inflow_fen` BIGINT NOT NULL DEFAULT 0 COMMENT '入账（分）',
  `outflow_fen` BIGINT NOT NULL DEFAULT 0 COMMENT '出账（分）',
  `frozen_delta_fen` BIGINT NOT NULL DEFAULT 0 COMMENT '冻结变动（分）',
  `closing_fen` BIGINT NOT NULL DEFAULT 0 COMMENT '期末可用（分）',
  `expected_closing_fen` BIGINT NOT NULL DEFAULT 0 COMMENT '推演期末（分）',
  `balanced` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '恒等式是否成立',
  `detail` VARCHAR(512) NULL DEFAULT NULL COMMENT '不平明细',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`check_date`,`account_no`),
  KEY `idx_1` (`tenant_id`,`check_date`,`balanced`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='每日余额巡检（期初+入账−出账−冻结=期末）';

-- 7) 发票审核状态机字段（申请 → 审核 → 开具 → 交付 → 红冲/作废）。
ALTER TABLE `invoice`
  ADD COLUMN `approved_at` DATETIME(3) NULL DEFAULT NULL COMMENT '审核通过时刻' AFTER `requested_at`,
  ADD COLUMN `approved_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '审核人' AFTER `approved_at`,
  ADD COLUMN `review_remark` VARCHAR(256) NULL DEFAULT NULL COMMENT '审核意见' AFTER `approved_by`,
  ADD COLUMN `voided_at` DATETIME(3) NULL DEFAULT NULL COMMENT '作废时刻' AFTER `delivered_at`,
  ADD COLUMN `void_reason` VARCHAR(128) NULL DEFAULT NULL COMMENT '作废原因' AFTER `voided_at`;

-- 8) 平台退款记录权限码（§9.9.8#3；已有则忽略）。
INSERT IGNORE INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('trade.refund.read', '平台退款记录查询', 'trade', 'refund', 'read', 'P-OP-06',
   '/v1/admin/refunds', 'L1', 'PUBLISHED', NOW(3), 'v22_trade_settle'),
  ('trade.refund.write', '平台退款重试/处置', 'trade', 'refund', 'write', 'P-OP-06',
   '/v1/admin/refunds/retry', 'L3', 'PUBLISHED', NOW(3), 'v22_trade_settle');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v22_trade_settle', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('trade.refund.read', 'trade.refund.write')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';

-- 9) 新增任务执行器登记（启动校验要求执行器与 job_definition 一致）。
INSERT INTO `job_definition`
  (`job_code`, `job_name`, `category`, `financial`, `dimension`, `cron_expr`,
   `timeout_seconds`, `retry_times`, `retry_backoff_seconds`,
   `alarm_group`, `handbook_url`, `owner`, `status`, `remark`, `created_by`)
VALUES
  ('T-PAYOUT-ARCHIVE', '划付归档（5 年）', 'FUND', 1, 'SINGLE', '0 20 4 * * ?',
   600, 1, 60, 'fund-oncall', '/docs/ops/T-PAYOUT-ARCHIVE.md', 'finance',
   'ENABLED', '§10.7 指令/复核/回执/退票归档 5 年；只推进归档状态，不删除记录', 'v22_trade_settle'),
  ('T-BALANCE-PATROL', '每日余额巡检', 'FUND', 1, 'SINGLE', '0 10 2 * * ?',
   900, 1, 60, 'fund-oncall', '/docs/ops/T-BALANCE-PATROL.md', 'finance',
   'ENABLED', '§10.1 期初+入账−出账−冻结=期末；不成立当日禁止结算', 'v22_trade_settle'),
  ('T-RECON-AUTO-REGISTER', '差异已登记自动出口', 'RECON', 0, 'SINGLE', '0 30 3 * * ?',
   600, 1, 60, 'recon-oncall', '/docs/ops/T-RECON-AUTO-REGISTER.md', 'finance',
   'ENABLED', '§11.4 已转人工且超 24h 的差异落已登记；不得自动进入已调账', 'v22_trade_settle')
ON DUPLICATE KEY UPDATE `status` = VALUES(`status`), `remark` = VALUES(`remark`);
