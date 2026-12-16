-- V103（S09 基础批）：审批中心补齐 + 日志中心渠道交互/安全事件表 + job_record 补列 + 权限码。
-- 依据：09 清单 §9.9（S09 要点 ①–⑥）、37 号报告 §5 S09 缺口、主文档 §15.1/§15.3/§15.4/§15.6。
-- 不修改任何既有 Flyway 脚本；本文件只新增/加列/加索引。
-- 回滚（手工，仅紧急时）：
--   DROP TABLE security_event_log; DROP TABLE channel_api_log;
--   ALTER TABLE approval_order DROP COLUMN title, DROP COLUMN content;
--   ALTER TABLE job_record DROP KEY idx_3, DROP COLUMN rerun_count, DROP COLUMN fail_reason,
--     DROP COLUMN trigger_type, DROP COLUMN operator;
--   DELETE FROM role_permission WHERE perm_code IN ('gov.approval.create',
--     'gov.audit.log.channelread','gov.audit.log.securityread');
--   DELETE FROM permission_code WHERE perm_code IN ('gov.approval.create',
--     'gov.audit.log.channelread','gov.audit.log.securityread');

-- 1) 审批单：标题 / 内容摘要（§15.1 审批中心展示与排查必需；发起人已有 submitter 列）。
ALTER TABLE `approval_order`
  ADD COLUMN `title` VARCHAR(128) NULL DEFAULT NULL COMMENT '审批标题' AFTER `submitter`,
  ADD COLUMN `content` VARCHAR(1024) NULL DEFAULT NULL COMMENT '审批内容摘要（敏感字段脱敏）' AFTER `title`;

-- 2) job_record 补列（§15.4.3 任务执行日志：操作人、触发方式、失败原因、重跑计数）。
ALTER TABLE `job_record`
  ADD COLUMN `operator` VARCHAR(64) NULL DEFAULT NULL COMMENT '触发/操作人（调度触发为 SYSTEM）' AFTER `rerun_of`,
  ADD COLUMN `trigger_type` VARCHAR(16) NOT NULL DEFAULT 'MANUAL' COMMENT '触发方式：MANUAL / SCHEDULED' AFTER `operator`,
  ADD COLUMN `fail_reason` VARCHAR(512) NULL DEFAULT NULL COMMENT '失败原因摘要' AFTER `trigger_type`,
  ADD COLUMN `rerun_count` INT NOT NULL DEFAULT 0 COMMENT '重跑次数累计' AFTER `fail_reason`,
  ADD KEY `idx_3` (`trigger_type`, `planned_at`);

-- 3) 渠道交互日志（§15.6.1：下单/查单/退款/回调的请求与响应脱敏快照，180 天，平台技术/渠道运营可见）。
CREATE TABLE `channel_api_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `channel_code` VARCHAR(32) NOT NULL COMMENT '渠道编码',
  `direction` VARCHAR(16) NOT NULL COMMENT '方向：OUTBOUND 平台→渠道 / INBOUND 渠道→平台（回调）',
  `api` VARCHAR(128) NOT NULL COMMENT '接口（下单/查单/退款/回调等）',
  `cost_ms` INT NULL DEFAULT NULL COMMENT '耗时（毫秒）',
  `success` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否成功',
  `result_code` VARCHAR(32) NULL DEFAULT NULL COMMENT '结果码',
  `ref_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '关联业务单号（out_trade_no / channel_trade_no / refund_no）',
  `snapshot_json` JSON NULL DEFAULT NULL COMMENT '请求/响应脱敏快照（§4.11.1；不落密钥与报文原文）',
  PRIMARY KEY (`id`),
  KEY `idx_1` (`channel_code`, `created_at`),
  KEY `idx_2` (`ref_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='渠道交互日志（§15.6.1）。脱敏快照，只增不改；查询走日志中心 category=CHANNEL_API。';

-- 4) 安全事件日志（§15.6.1：越权、验签失败、异常登录、密钥访问，5 年，平台安全/审计可见）。
CREATE TABLE `security_event_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `event_type` VARCHAR(32) NOT NULL COMMENT '事件类型：FORBIDDEN 越权 / VERIFY_FAIL 验签失败 / ABNORMAL_LOGIN 异常登录 / KEY_ACCESS 密钥访问',
  `level` VARCHAR(8) NOT NULL DEFAULT 'P2' COMMENT '等级：P0 / P1 / P2 / P3',
  `subject` VARCHAR(64) NULL DEFAULT NULL COMMENT '主体账号（账号不存在时为空）',
  `tenant_id` VARCHAR(32) NULL DEFAULT NULL COMMENT '关联租户',
  `summary` VARCHAR(512) NOT NULL COMMENT '事件摘要（脱敏）',
  PRIMARY KEY (`id`),
  KEY `idx_1` (`event_type`, `created_at`),
  KEY `idx_2` (`subject`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='安全事件日志（§15.6.1）。只增不改；查询走日志中心 category=SECURITY。';

-- 5) 权限码（S09）：审批单创建 + 日志中心渠道交互/安全事件查询；全部授予平台租户内置 ADMIN
--    （对齐 V86/V94/V98 写法：permission_code 直接 INSERT（uk_1 幂等），role_permission 用 INSERT IGNORE）。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('gov.approval.create','审批单创建','gov','approval','create','P-OP-11','/v1/admin/approvals','L2','PUBLISHED',NOW(3),'v103'),
  ('gov.audit.log.channelread','渠道交互日志查询','gov','audit.log','channelread','P-OP-11','/v1/admin/logs/channel_api','L1','PUBLISHED',NOW(3),'v103'),
  ('gov.audit.log.securityread','安全事件日志查询','gov','audit.log','securityread','P-OP-11','/v1/admin/logs/security','L2','PUBLISHED',NOW(3),'v103');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v103', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('gov.approval.create','gov.audit.log.channelread','gov.audit.log.securityread')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
