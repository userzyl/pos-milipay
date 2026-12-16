-- V20261213300000（日志中心资金类日志补齐，§15.6.1 / §15.6.2 / §4.11.1 / §9.9）
-- 只新增列与索引，不改既有列语义；日志表只增不改，禁止 UPDATE/DELETE。
-- 回滚（手工，仅紧急时）：
--   ALTER TABLE channel_api_log DROP KEY idx_fund_1, DROP KEY idx_fund_2, DROP KEY idx_fund_3,
--     DROP KEY idx_fund_4, DROP KEY idx_fund_5, DROP COLUMN mch_no, DROP COLUMN sp_no,
--     DROP COLUMN tenant_id, DROP COLUMN biz_no, DROP COLUMN out_trade_no, DROP COLUMN refund_no,
--     DROP COLUMN settle_no, DROP COLUMN source_no, DROP COLUMN amount, DROP COLUMN fund_action,
--     DROP COLUMN trigger_type, DROP COLUMN channel_status, DROP COLUMN client_ip,
--     DROP COLUMN request_digest, DROP COLUMN response_digest, DROP COLUMN payload_ref;
--   ALTER TABLE callback_record DROP KEY idx_fund_1, DROP KEY idx_fund_2, DROP COLUMN notify_id,
--     DROP COLUMN out_trade_no, DROP COLUMN channel_trade_no, DROP COLUMN amount,
--     DROP COLUMN source_no, DROP COLUMN client_ip, DROP COLUMN cost_ms;
--   ALTER TABLE job_record DROP KEY idx_fund_1, DROP KEY idx_fund_2, DROP COLUMN tenant_id,
--     DROP COLUMN batch_no, DROP COLUMN biz_no, DROP COLUMN amount;
--   ALTER TABLE export_audit DROP KEY idx_fund_1, DROP COLUMN tenant_id;

-- 1) 渠道交互日志：补资金类字段。原始报文只存加密归档引用（payload_ref），不落明文。
ALTER TABLE `channel_api_log`
  ADD COLUMN `tenant_id` VARCHAR(32) NULL DEFAULT NULL COMMENT '数据域租户（回调/查单可解析时回填）' AFTER `trace_id`,
  ADD COLUMN `mch_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '商户号（可解析时）' AFTER `tenant_id`,
  ADD COLUMN `sp_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '服务商号（可解析时）' AFTER `mch_no`,
  ADD COLUMN `biz_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '统一业务单号（ref_no 归一）' AFTER `ref_no`,
  ADD COLUMN `out_trade_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '商户订单号' AFTER `biz_no`,
  ADD COLUMN `refund_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '退款单号' AFTER `out_trade_no`,
  ADD COLUMN `settle_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '结算单号' AFTER `refund_no`,
  ADD COLUMN `source_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '号源' AFTER `settle_no`,
  ADD COLUMN `amount` BIGINT NULL DEFAULT NULL COMMENT '金额（分）' AFTER `source_no`,
  ADD COLUMN `fund_action` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否资金动作：1 是 / 0 否' AFTER `amount`,
  ADD COLUMN `trigger_type` VARCHAR(16) NULL DEFAULT NULL COMMENT '触发方：MANUAL / GRADIENT / JOB / CALLBACK / SYSTEM' AFTER `fund_action`,
  ADD COLUMN `channel_status` VARCHAR(32) NULL DEFAULT NULL COMMENT '渠道原始状态/结果码' AFTER `trigger_type`,
  ADD COLUMN `client_ip` VARCHAR(64) NULL DEFAULT NULL COMMENT '来源 IP（回调等入口可取得时）' AFTER `channel_status`,
  ADD COLUMN `request_digest` VARCHAR(512) NULL DEFAULT NULL COMMENT '请求脱敏摘要（不含密钥/卡号/证件号/开放标识）' AFTER `client_ip`,
  ADD COLUMN `response_digest` VARCHAR(512) NULL DEFAULT NULL COMMENT '响应脱敏摘要' AFTER `request_digest`,
  ADD COLUMN `payload_ref` VARCHAR(128) NULL DEFAULT NULL COMMENT '原始报文加密归档引用（对象存储 key；无 KMS 时仅存密文引用）' AFTER `response_digest`,
  ADD KEY `idx_fund_1` (`tenant_id`, `created_at`, `ref_no`),
  ADD KEY `idx_fund_2` (`out_trade_no`, `created_at`),
  ADD KEY `idx_fund_3` (`refund_no`, `created_at`),
  ADD KEY `idx_fund_4` (`settle_no`, `created_at`),
  ADD KEY `idx_fund_5` (`trace_id`, `created_at`);

-- 2) 回调记录：补通知号、渠道单号、金额、号源、入口 IP、处理耗时。
ALTER TABLE `callback_record`
  ADD COLUMN `notify_id` VARCHAR(128) NULL DEFAULT NULL COMMENT '渠道通知号（支付宝 notify_id / 微信通知 ID）' AFTER `pay_no`,
  ADD COLUMN `out_trade_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '商户订单号（= 渠道回传 out_trade_no）' AFTER `notify_id`,
  ADD COLUMN `channel_trade_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '渠道交易号（transaction_id / trade_no）' AFTER `out_trade_no`,
  ADD COLUMN `amount` BIGINT NULL DEFAULT NULL COMMENT '回调金额（分）' AFTER `channel_trade_no`,
  ADD COLUMN `source_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '号源' AFTER `amount`,
  ADD COLUMN `client_ip` VARCHAR(64) NULL DEFAULT NULL COMMENT '回调来源 IP' AFTER `source_no`,
  ADD COLUMN `cost_ms` INT NULL DEFAULT NULL COMMENT '处理耗时（毫秒）' AFTER `client_ip`,
  ADD KEY `idx_fund_1` (`tenant_id`, `received_at`, `out_trade_no`),
  ADD KEY `idx_fund_2` (`trace_id`, `received_at`);

-- 3) 任务执行记录：补租户、批次、业务单号、影响金额，供资金类任务检索。
ALTER TABLE `job_record`
  ADD COLUMN `tenant_id` VARCHAR(32) NULL DEFAULT NULL COMMENT '数据域租户（平台级任务为空）' AFTER `trace_id`,
  ADD COLUMN `batch_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '批次号' AFTER `job_code`,
  ADD COLUMN `biz_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '业务单号（结算/划付/对账批次等）' AFTER `batch_no`,
  ADD COLUMN `amount` BIGINT NULL DEFAULT NULL COMMENT '影响金额（分，资金类任务）' AFTER `cost_ms`,
  ADD KEY `idx_fund_1` (`tenant_id`, `planned_at`, `job_code`),
  ADD KEY `idx_fund_2` (`batch_no`, `planned_at`);

-- 4) 导出审计：补租户列，导出日志中心可按租户收窄；平台全量导出 tenant_id 为空。
ALTER TABLE `export_audit`
  ADD COLUMN `tenant_id` VARCHAR(32) NULL DEFAULT NULL COMMENT '导出数据域租户（平台全量为空）' AFTER `trace_id`,
  ADD KEY `idx_fund_1` (`tenant_id`, `created_at`);
