-- V105（S07 收口，09 清单 §9.7 / 37 号报告 §5）：五项补齐一次性迁移。
--
-- 内容：
--   1) account_flow 增加 freeze_expires_at（§10.1 冻结必须有到期时间）+ 到期巡检索引；
--   2) payout_order.fail_count 注释与"重试 3 次转人工"口径对齐（≥3 转人工）；
--   3) split_receiver 补 §10.2 实名/税务/准入列（企业：营业执照+对公+户名；
--      个人：实名+银行卡+人脸核身+代扣代缴+年度上限）；
--   4) 新表 withdraw_order（提现状态机，状态值对齐 payout，裁决 2 不新增取值）；
--   5) job_definition 登记 T-FREEZE-EXPIRE（冻结到期巡检执行器）；
--   6) permission_code 新增 4 码并授予平台内置 ADMIN：
--      finance.splitreceiver.write/read、finance.withdraw.write/read。
--
-- 回滚：
--   DELETE FROM role_permission WHERE perm_code IN
--     ('finance.splitreceiver.write','finance.splitreceiver.read',
--      'finance.withdraw.write','finance.withdraw.read');
--   DELETE FROM permission_code WHERE perm_code IN
--     ('finance.splitreceiver.write','finance.splitreceiver.read',
--      'finance.withdraw.write','finance.withdraw.read');
--   DELETE FROM job_definition WHERE job_code='T-FREEZE-EXPIRE';
--   DROP TABLE withdraw_order;
--   ALTER TABLE split_receiver
--     DROP COLUMN year_split_total_fen, DROP COLUMN annual_cap_fen,
--     DROP COLUMN tax_receipt_ref, DROP COLUMN tax_withhold_by,
--     DROP COLUMN tax_withhold_type, DROP COLUMN face_verified,
--     DROP COLUMN bank_card_no_mask, DROP COLUMN id_card_no_mask,
--     DROP COLUMN corporate_account_no_mask, DROP COLUMN business_license_no,
--     DROP COLUMN receiver_name, DROP COLUMN review_status;
--   ALTER TABLE payout_order
--     MODIFY COLUMN `fail_count` SMALLINT NOT NULL DEFAULT 0 COMMENT '失败次数（3 次转人工）';
--   ALTER TABLE account_flow DROP INDEX idx_expire, DROP COLUMN freeze_expires_at;

-- 1) account_flow 冻结到期（§10.1：冻结必须有到期时间，不允许无期限冻结）
ALTER TABLE `account_flow`
  ADD COLUMN `freeze_expires_at` DATETIME(3) NULL DEFAULT NULL
      COMMENT '冻结到期时刻：仅冻结类流水（REFUND_FREEZE 等）写入；到期由 T-FREEZE-EXPIRE 巡检解冻' AFTER `occurred_at`,
  ADD INDEX `idx_expire` (`biz_type`, `freeze_expires_at`);

-- 2) payout_order.fail_count 注释对齐（原注释"3 次转人工"与 PayoutServiceImpl 实际口径统一）
ALTER TABLE `payout_order`
  MODIFY COLUMN `fail_count` SMALLINT NOT NULL DEFAULT 0
      COMMENT '失败次数（failCount<3 可重新提交重试；≥3 转人工 manual_required=1 + P1 告警）';

-- 3) split_receiver §10.2 准入/实名/税务补列（无数据来源的字段先落结构，缺口见 29/30 号报告）
ALTER TABLE `split_receiver`
  ADD COLUMN `review_status` VARCHAR(16) NOT NULL DEFAULT 'PENDING'
      COMMENT '审核状态：PENDING / APPROVED / REJECTED（§10.2 建档→审核→授权）' AFTER `auth_status`,
  ADD COLUMN `receiver_name` VARCHAR(128) NULL DEFAULT NULL
      COMMENT '户名（企业）/实名姓名（个人）' AFTER `receiver_type`,
  ADD COLUMN `business_license_no` VARCHAR(64) NULL DEFAULT NULL
      COMMENT '营业执照号（企业接收方必填）' AFTER `receiver_name`,
  ADD COLUMN `corporate_account_no_mask` VARCHAR(64) NULL DEFAULT NULL
      COMMENT '对公账户（掩码存储）' AFTER `business_license_no`,
  ADD COLUMN `id_card_no_mask` VARCHAR(64) NULL DEFAULT NULL
      COMMENT '身份证号（掩码存储，个人接收方必填）' AFTER `corporate_account_no_mask`,
  ADD COLUMN `bank_card_no_mask` VARCHAR(64) NULL DEFAULT NULL
      COMMENT '本人银行卡（掩码存储，个人接收方必填）' AFTER `id_card_no_mask`,
  ADD COLUMN `face_verified` TINYINT(1) NOT NULL DEFAULT 0
      COMMENT '人脸核身：0=未核身 / 1=已核身（个人接收方必须为 1）' AFTER `bank_card_no_mask`,
  ADD COLUMN `tax_withhold_type` VARCHAR(16) NULL DEFAULT NULL
      COMMENT '代扣代缴类型：LABOR=劳务报酬 / BUSINESS=经营所得（个人接收方必填，无法完成代扣不得开通）' AFTER `face_verified`,
  ADD COLUMN `tax_withhold_by` VARCHAR(64) NULL DEFAULT NULL
      COMMENT '扣缴义务人（平台或商户）' AFTER `tax_withhold_type`,
  ADD COLUMN `tax_receipt_ref` VARCHAR(128) NULL DEFAULT NULL
      COMMENT '完税凭证引用' AFTER `tax_withhold_by`,
  ADD COLUMN `annual_cap_fen` BIGINT NULL DEFAULT NULL
      COMMENT '单人年度累计分账上限（分，个人接收方）' AFTER `tax_receipt_ref`,
  ADD COLUMN `year_split_total_fen` BIGINT NOT NULL DEFAULT 0
      COMMENT '当年累计分账金额（分，个人接收方超限转企业主体；由统计任务维护）' AFTER `annual_cap_fen`;

-- 4) 提现单（§10.4：申请→审核→打款中→成功/失败；只能提可提现余额，不可提冻结与在途）
CREATE TABLE `withdraw_order` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL COMMENT '链路追踪',
  `withdraw_no` VARCHAR(32) NOT NULL COMMENT '提现单号',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `mch_no` VARCHAR(32) NOT NULL COMMENT '商户号',
  `account_no` VARCHAR(64) NOT NULL COMMENT '提现账户',
  `amount` BIGINT NOT NULL COMMENT '提现金额（分）',
  `status` VARCHAR(16) NOT NULL DEFAULT 'DRAFT'
      COMMENT 'DRAFT / REVIEWED / SUBMITTED / PAID / REJECTED（状态值对齐 payout_order，裁决 2 不新增取值）',
  `reviewer1` VARCHAR(64) NULL DEFAULT NULL COMMENT '复核人一',
  `reviewer2` VARCHAR(64) NULL DEFAULT NULL COMMENT '复核人二',
  `submitted_at` DATETIME(3) NULL DEFAULT NULL COMMENT '提交（划付）时刻',
  `paid_at` DATETIME(3) NULL DEFAULT NULL COMMENT '到账时刻',
  `fail_count` SMALLINT NOT NULL DEFAULT 0 COMMENT '失败次数（<3 可重试；≥3 转人工）',
  `fail_reason` VARCHAR(128) NULL DEFAULT NULL COMMENT '失败原因',
  `manual_required` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '转人工处置标志：0=否，1=待人工处理',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`withdraw_no`),
  KEY `idx_1` (`status`,`submitted_at`),
  KEY `idx_2` (`tenant_id`,`mch_no`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='提现单。双人复核；只能提可提现余额，不可提冻结与在途，必须走持牌机构（§10.4）。';

-- 5) T-FREEZE-EXPIRE 执行器登记（冻结到期巡检：解冻回 available + 告警）
INSERT INTO `job_definition`
  (`job_code`, `job_name`, `category`, `financial`, `dimension`, `cron_expr`,
   `timeout_seconds`, `retry_times`, `retry_backoff_seconds`,
   `alarm_group`, `handbook_url`, `owner`, `status`, `remark`, `created_by`)
VALUES
  ('T-FREEZE-EXPIRE', '冻结到期巡检', 'FUND', 1, 'SINGLE', '0 40 3 * * ?',
   600, 2, 60, 'fund-oncall', '/docs/ops/T-FREEZE-EXPIRE.md', 'finance',
   'ENABLED', '扫描 freeze_expires_at 到期的冻结流水解冻回 available；幂等凭证 ref_no=FZ-REL:{flowId}', 'v105')
ON DUPLICATE KEY UPDATE `status` = VALUES(`status`), `remark` = VALUES(`remark`);

-- 6) 权限码种子（对齐 V98 写法：permission_code 直插 + role_permission INSERT IGNORE 授 ADMIN）
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('finance.splitreceiver.write','分账接收方建档与授权','finance','splitreceiver','write','P-OP-13','/v1/admin/settle/split-receivers','L3','PUBLISHED',NOW(3),'v105'),
  ('finance.splitreceiver.read','分账接收方查询','finance','splitreceiver','read','P-OP-13','/v1/admin/settle/split-receivers','L1','PUBLISHED',NOW(3),'v105'),
  ('finance.withdraw.write','提现申请/复核/划付','finance','withdraw','write','P-OP-13','/v1/admin/settle/withdraws','L3','PUBLISHED',NOW(3),'v105'),
  ('finance.withdraw.read','提现单查询','finance','withdraw','read','P-OP-13','/v1/admin/settle/withdraws','L1','PUBLISHED',NOW(3),'v105');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v105', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('finance.splitreceiver.write','finance.splitreceiver.read',
                     'finance.withdraw.write','finance.withdraw.read')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
