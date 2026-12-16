-- V53（P0 B-08 / §15.4.2、AUD-15）：任务定义持久化 + 40 项登记。
--
-- 原实现 JobRegistry 把 38 项硬编码在程序里（缺 T-LIFECYCLE / T-REFUND-QUERY），
-- 改 cron 需发版、资金类任务误配无人察觉、停用唯一职责任务无校验。
--
-- 本迁移把定义搬到表里，并提供 40 项种子（= T-01～T-38 + T-LIFECYCLE + T-REFUND-QUERY，
-- 与 §15.4.1 登记口径一致）。
--
-- 编辑边界（§15.4.2）：
--   - 允许改：cron、超时、重试、告警组、启停、负责人；
--   - 不允许改：任务编码（全局唯一、创建后不可改）、分片维度（改必须发版）；
--   - 禁止物理删除，只能 DISABLED。

CREATE TABLE `job_definition` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `job_code` VARCHAR(32) NOT NULL COMMENT '任务编码（全局唯一，创建后不可改）',
  `job_name` VARCHAR(64) NOT NULL COMMENT '任务名称',
  `category` VARCHAR(16) NOT NULL COMMENT 'FUND / RECON / TRADE / NOTIFY / ALERT / MAINT',
  `financial` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '资金属性；1 需双人复核',
  `dimension` VARCHAR(16) NOT NULL COMMENT '分片维度：CHANNEL / MOD / TENANT / SINGLE',
  `cron_expr` VARCHAR(64) NOT NULL COMMENT 'cron（6 位，秒级）',
  `timeout_seconds` INT NOT NULL DEFAULT 600 COMMENT '超时（秒）',
  `retry_times` TINYINT NOT NULL DEFAULT 0 COMMENT '失败重试次数',
  `retry_backoff_seconds` INT NOT NULL DEFAULT 60 COMMENT '退避（秒）',
  `alarm_group` VARCHAR(64) NULL DEFAULT NULL COMMENT '告警接收组',
  `handbook_url` VARCHAR(512) NULL DEFAULT NULL COMMENT '处置手册链接（新建必填）',
  `owner` VARCHAR(64) NULL DEFAULT NULL COMMENT '负责人',
  `status` VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED / DISABLED',
  `exclusive_duty` VARCHAR(64) NULL DEFAULT NULL COMMENT '唯一承担的单据类型；停用前校验',
  `remark` VARCHAR(256) NULL DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`job_code`),
  KEY `idx_1` (`category`,`status`),
  KEY `idx_2` (`financial`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务定义。编码不可改、分片不可改、禁物理删除（§15.4.2）。';

-- 40 项种子：类别/资金属性/分片维度与 §15.4.1 分类表对齐。
INSERT INTO `job_definition`
  (`job_code`, `job_name`, `category`, `financial`, `dimension`, `cron_expr`,
   `alarm_group`, `handbook_url`, `status`, `created_by`)
VALUES
  ('T-01','支付结果补偿','FUND',1,'CHANNEL','0 10 1 * * ?','fund-oncall','/docs/ops/T-01.md','ENABLED','v53'),
  ('T-02','渠道对账补拉','FUND',1,'CHANNEL','0 20 1 * * ?','fund-oncall','/docs/ops/T-02.md','ENABLED','v53'),
  ('T-03','分账发放提醒','FUND',1,'CHANNEL','0 30 1 * * ?','fund-oncall','/docs/ops/T-03.md','ENABLED','v53'),
  ('T-04','分润发放核对','FUND',1,'CHANNEL','0 40 1 * * ?','fund-oncall','/docs/ops/T-04.md','ENABLED','v53'),
  ('T-05','结算划付提醒','FUND',1,'CHANNEL','0 50 1 * * ?','fund-oncall','/docs/ops/T-05.md','ENABLED','v53'),
  ('T-06','划付回单拉取','FUND',1,'CHANNEL','0 0 2 * * ?','fund-oncall','/docs/ops/T-06.md','ENABLED','v53'),
  ('T-07','保证金核对','FUND',1,'CHANNEL','0 10 2 * * ?','fund-oncall','/docs/ops/T-07.md','ENABLED','v53'),
  ('T-08','尾差归集','FUND',1,'CHANNEL','0 20 2 * * ?','fund-oncall','/docs/ops/T-08.md','ENABLED','v53'),
  ('T-09','账户余额对平','FUND',1,'CHANNEL','0 30 2 * * ?','fund-oncall','/docs/ops/T-09.md','ENABLED','v53'),
  ('T-10','资金台账校验','FUND',1,'CHANNEL','0 40 2 * * ?','fund-oncall','/docs/ops/T-10.md','ENABLED','v53'),
  ('T-11','拉取对账单','RECON',1,'CHANNEL','0 30 2 * * ?','recon-oncall','/docs/ops/T-11.md','ENABLED','v53'),
  ('T-12','解析对账单','RECON',1,'CHANNEL','0 0 3 * * ?','recon-oncall','/docs/ops/T-12.md','ENABLED','v53'),
  ('T-13','比对差异','RECON',1,'CHANNEL','0 30 3 * * ?','recon-oncall','/docs/ops/T-13.md','ENABLED','v53'),
  ('T-14','差异入池','RECON',1,'CHANNEL','0 0 4 * * ?','recon-oncall','/docs/ops/T-14.md','ENABLED','v53'),
  ('T-15','价税校验','RECON',1,'CHANNEL','0 30 4 * * ?','recon-oncall','/docs/ops/T-15.md','ENABLED','v53'),
  ('T-16','对账批次归档','RECON',1,'CHANNEL','0 0 5 * * ?','recon-oncall','/docs/ops/T-16.md','ENABLED','v53'),
  ('T-17','对账汇总上报','RECON',1,'CHANNEL','0 30 5 * * ?','recon-oncall','/docs/ops/T-17.md','ENABLED','v53'),
  ('T-18','未知态查单','TRADE',1,'MOD','0 */5 * * * ?','trade-oncall','/docs/ops/T-18.md','ENABLED','v53'),
  ('T-19','超时关单','TRADE',1,'MOD','0 */5 * * * ?','trade-oncall','/docs/ops/T-19.md','ENABLED','v53'),
  ('T-20','异常池推进','TRADE',1,'MOD','0 */5 * * * ?','trade-oncall','/docs/ops/T-20.md','ENABLED','v53'),
  ('T-21','异常池 24h 终态','TRADE',1,'MOD','0 */10 * * * ?','trade-oncall','/docs/ops/T-21.md','ENABLED','v53'),
  ('T-22','支付结果补偿','TRADE',1,'MOD','0 */5 * * * ?','trade-oncall','/docs/ops/T-22.md','ENABLED','v53'),
  ('T-23','合单子单收敛','TRADE',1,'MOD','0 */5 * * * ?','trade-oncall','/docs/ops/T-23.md','ENABLED','v53'),
  ('T-24','回调重投','NOTIFY',0,'TENANT','0 */1 * * * ?','notify-oncall','/docs/ops/T-24.md','ENABLED','v53'),
  ('T-25','商户通知','NOTIFY',0,'TENANT','0 */1 * * * ?','notify-oncall','/docs/ops/T-25.md','ENABLED','v53'),
  ('T-26','短信推送','NOTIFY',0,'TENANT','0 */1 * * * ?','notify-oncall','/docs/ops/T-26.md','ENABLED','v53'),
  ('T-27','消息推送','NOTIFY',0,'TENANT','0 */1 * * * ?','notify-oncall','/docs/ops/T-27.md','ENABLED','v53'),
  ('T-28','指标巡检','ALERT',0,'SINGLE','0 */5 * * * ?','ops-oncall','/docs/ops/T-28.md','ENABLED','v53'),
  ('T-29','阈值判定','ALERT',0,'SINGLE','0 */5 * * * ?','ops-oncall','/docs/ops/T-29.md','ENABLED','v53'),
  ('T-30','告警升级','ALERT',0,'SINGLE','0 */5 * * * ?','ops-oncall','/docs/ops/T-30.md','ENABLED','v53'),
  ('T-31','号源健康刷新','ALERT',0,'SINGLE','0 */5 * * * ?','ops-oncall','/docs/ops/T-31.md','ENABLED','v53'),
  ('T-32','证书到期预警','ALERT',0,'SINGLE','0 0 9 * * ?','ops-oncall','/docs/ops/T-32.md','ENABLED','v53'),
  ('T-33','租户欠费巡检','ALERT',0,'SINGLE','0 0 8 * * ?','ops-oncall','/docs/ops/T-33.md','ENABLED','v53'),
  ('T-34','风险巡检','ALERT',0,'SINGLE','0 0 3 * * ?','risk-oncall','/docs/ops/T-34.md','ENABLED','v53'),
  ('T-35','日切','MAINT',1,'SINGLE','0 0 0 * * ?','ops-oncall','/docs/ops/T-35.md','ENABLED','v53'),
  ('T-36','归档','MAINT',1,'SINGLE','0 30 4 * * ?','ops-oncall','/docs/ops/T-36.md','ENABLED','v53'),
  ('T-37','补归档','MAINT',1,'SINGLE','0 0 5 * * ?','ops-oncall','/docs/ops/T-37.md','ENABLED','v53'),
  ('T-38','数据清理','MAINT',1,'SINGLE','0 0 4 * * ?','ops-oncall','/docs/ops/T-38.md','ENABLED','v53'),
  ('T-LIFECYCLE','租户生命周期推进','MAINT',1,'SINGLE','0 0 2 * * ?','ops-oncall','/docs/ops/T-LIFECYCLE.md','ENABLED','v53'),
  ('T-REFUND-QUERY','退款未知态查单','TRADE',1,'MOD','0 */5 * * * ?','trade-oncall','/docs/ops/T-REFUND-QUERY.md','ENABLED','v53');

-- 唯一承担职责的任务登记：停用前必须校验，避免"某类单据永久无人处理"。
UPDATE `job_definition` SET `exclusive_duty` = 'REFUND_UNKNOWN' WHERE `job_code` = 'T-REFUND-QUERY';
UPDATE `job_definition` SET `exclusive_duty` = 'DATA_RETENTION' WHERE `job_code` = 'T-LIFECYCLE';
UPDATE `job_definition` SET `exclusive_duty` = 'DAY_CUT' WHERE `job_code` = 'T-35';
