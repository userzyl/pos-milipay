-- V20261213290000（v25_missing_jobs）：补齐 25 项缺失任务 / 3 项已实现但未进静态基线的任务
-- 的 job_definition 种子与处置手册入口。
--
-- 背景：T-01～T-38 与三个实现 jobCode 在 V53/V22 已有登记；本迁移只做幂等补种，
-- 不修改历史迁移、不改 job_code/分片维度、不覆盖运行期启停（避免把人工 DISABLED 重新打开）。
--
-- 回滚：本迁移只做 INSERT/字段补齐，回滚仅需删除本次新增行（不删 V53/V22 已有行）；
--      已有行只更新 handbook_url，如需恢复按审计记录改回。
--
-- 注意：V53 中 T-01～T-07、T-15、T-23 的 job_name 为早期口径（如 T-01=支付结果补偿、
-- T-15=价税校验、T-23=合单子单收敛），与 25 册/需求 §15.4 的现行语义不一致。
-- 本迁移不改 job_name（避免静默改语义），执行器按 25 册语义实现；名称对齐需单独评审。

INSERT INTO `job_definition`
  (`job_code`, `job_name`, `category`, `financial`, `dimension`, `cron_expr`,
   `alarm_group`, `handbook_url`, `owner`, `status`, `created_by`)
VALUES
  ('T-01','结算单生成','FUND',1,'CHANNEL','0 10 1 * * ?','fund-oncall','/docs/ops/T-01.md','finance','ENABLED','v25'),
  ('T-02','结算复核提醒','FUND',1,'CHANNEL','0 20 1 * * ?','fund-oncall','/docs/ops/T-02.md','finance','ENABLED','v25'),
  ('T-03','分账执行/重试','FUND',1,'CHANNEL','0 30 1 * * ?','fund-oncall','/docs/ops/T-03.md','finance','ENABLED','v25'),
  ('T-04','结算结果核对','FUND',1,'CHANNEL','0 40 1 * * ?','fund-oncall','/docs/ops/T-04.md','finance','ENABLED','v25'),
  ('T-05','划付执行提醒','FUND',1,'CHANNEL','0 50 1 * * ?','fund-oncall','/docs/ops/T-05.md','finance','ENABLED','v25'),
  ('T-06','分润发放','FUND',1,'CHANNEL','0 0 2 * * ?','fund-oncall','/docs/ops/T-06.md','finance','ENABLED','v25'),
  ('T-07','账户资金巡检','FUND',1,'CHANNEL','0 10 2 * * ?','fund-oncall','/docs/ops/T-07.md','finance','ENABLED','v25'),
  ('T-09','尾差台账汇总','FUND',1,'CHANNEL','0 30 2 * * ?','fund-oncall','/docs/ops/T-09.md','finance','ENABLED','v25'),
  ('T-10','保证金流水核对','FUND',1,'CHANNEL','0 40 2 * * ?','fund-oncall','/docs/ops/T-10.md','finance','ENABLED','v25'),
  ('T-15','差异归属检查','RECON',1,'CHANNEL','0 30 4 * * ?','recon-oncall','/docs/ops/T-15.md','finance','ENABLED','v25'),
  ('T-17','对账结果汇总上报','RECON',1,'CHANNEL','0 30 5 * * ?','recon-oncall','/docs/ops/T-17.md','finance','ENABLED','v25'),
  ('T-23','挂单/关单巡检','TRADE',1,'MOD','0 */5 * * * ?','trade-oncall','/docs/ops/T-23.md','trade','ENABLED','v25'),
  ('T-24','商户回调重投','NOTIFY',0,'TENANT','0 */1 * * * ?','notify-oncall','/docs/ops/T-24.md','notify','ENABLED','v25'),
  ('T-25','商户通知补投','NOTIFY',0,'TENANT','0 */1 * * * ?','notify-oncall','/docs/ops/T-25.md','notify','ENABLED','v25'),
  ('T-26','短信推送','NOTIFY',0,'TENANT','0 */1 * * * ?','notify-oncall','/docs/ops/T-26.md','notify','ENABLED','v25'),
  ('T-27','消息推送','NOTIFY',0,'TENANT','0 */1 * * * ?','notify-oncall','/docs/ops/T-27.md','notify','ENABLED','v25'),
  ('T-28','指标巡检','ALERT',0,'SINGLE','0 */5 * * * ?','ops-oncall','/docs/ops/T-28.md','ops','ENABLED','v25'),
  ('T-29','阈值判定','ALERT',0,'SINGLE','0 */5 * * * ?','ops-oncall','/docs/ops/T-29.md','ops','ENABLED','v25'),
  ('T-30','告警升级','ALERT',0,'SINGLE','0 */5 * * * ?','ops-oncall','/docs/ops/T-30.md','ops','ENABLED','v25'),
  ('T-33','租户欠费巡检/降档','ALERT',0,'SINGLE','0 0 8 * * ?','ops-oncall','/docs/ops/T-33.md','ops','ENABLED','v25'),
  ('T-34','风险巡检计划生成','ALERT',0,'SINGLE','0 0 3 * * ?','risk-oncall','/docs/ops/T-34.md','risk','ENABLED','v25'),
  ('T-35','日切','MAINT',1,'SINGLE','0 0 0 * * ?','ops-oncall','/docs/ops/T-35.md','ops','ENABLED','v25'),
  ('T-36','归档','MAINT',1,'SINGLE','0 30 4 * * ?','ops-oncall','/docs/ops/T-36.md','ops','ENABLED','v25'),
  ('T-37','补归档','MAINT',1,'SINGLE','0 0 5 * * ?','ops-oncall','/docs/ops/T-37.md','compliance','ENABLED','v25'),
  ('T-38','数据清理','MAINT',1,'SINGLE','0 0 4 * * ?','ops-oncall','/docs/ops/T-38.md','compliance','ENABLED','v25'),
  ('T-BALANCE-PATROL','每日余额巡检','FUND',1,'SINGLE','0 10 2 * * ?','fund-oncall','/docs/ops/T-BALANCE-PATROL.md','finance','ENABLED','v25'),
  ('T-PAYOUT-ARCHIVE','划付归档（5 年）','FUND',1,'SINGLE','0 20 4 * * ?','fund-oncall','/docs/ops/T-PAYOUT-ARCHIVE.md','finance','ENABLED','v25'),
  ('T-RECON-AUTO-REGISTER','差异已登记自动出口','RECON',0,'SINGLE','0 30 3 * * ?','recon-oncall','/docs/ops/T-RECON-AUTO-REGISTER.md','finance','ENABLED','v25')
ON DUPLICATE KEY UPDATE
  `handbook_url` = VALUES(`handbook_url`),
  `owner` = COALESCE(`owner`, VALUES(`owner`));
