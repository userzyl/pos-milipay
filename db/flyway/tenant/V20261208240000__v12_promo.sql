-- V12（P2 / B-30 / §14.6 第 3201–3203 行）：营销与增值。
--
-- 文档四类：优惠券、满减折扣、会员积分、储值。
-- 红线（第 3203 行原文）：
--   券的叠加与互斥规则必须明确；退款按分摊退券；过期不退。
--   积分不计入资金、不可兑现金。
--   储值本金与赠金分离记账，赠金不可提现、不可转赠、需备案。
--   一旦出现"平台内可消费余额"，即触碰 G1。
--
-- 本迁移只落【券 + 满减 + 积分】三类的数据结构；储值不建"可消费余额"表，
-- 只在 promo_campaign 里保留"赠金不可提现"的规则位，避免误触 G1。
-- 结构上禁止资金余额：没有 balance/available/withdrawable 一类列。

CREATE TABLE `promo_campaign` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `campaign_no` VARCHAR(32) NOT NULL COMMENT '活动编号',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户；平台级活动为 0',
  `campaign_type` VARCHAR(16) NOT NULL COMMENT 'COUPON 券 / DISCOUNT 满减 / POINTS 积分 / STORED_RULE 储值规则（只存规则不存余额）',
  `name` VARCHAR(128) NOT NULL COMMENT '活动名称',
  `stack_rule` VARCHAR(16) NOT NULL DEFAULT 'EXCLUSIVE' COMMENT 'EXCLUSIVE 互斥 / STACKABLE 可叠加（第 3203 行"叠加与互斥规则必须明确"）',
  `stack_group` VARCHAR(32) NULL DEFAULT NULL COMMENT '叠加组；同组内按 stack_rule 判定',
  `threshold_fen` BIGINT NULL DEFAULT NULL COMMENT '满减门槛（分）；券类为空',
  `discount_fen` BIGINT NULL DEFAULT NULL COMMENT '优惠金额（分）；与 discount_rate_bp 二选一',
  `discount_rate_bp` INT NULL DEFAULT NULL COMMENT '折扣基点（如 8800 = 88 折）',
  `points_per_cent` INT NULL DEFAULT NULL COMMENT '积分：每消费 1 分给多少积分（积分不计入资金）',
  `valid_from` DATETIME(3) NOT NULL COMMENT '生效时刻',
  `valid_to` DATETIME(3) NOT NULL COMMENT '失效时刻；过期不退（第 3203 行）',
  `refund_policy` VARCHAR(16) NOT NULL DEFAULT 'PRORATA' COMMENT 'PRORATA 按分摊退券 / NONE 不退',
  `stored_principal_separated` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '储值本金与赠金分离记账（红线，恒为 1）',
  `stored_bonus_withdrawable` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '赠金可提现（红线，恒为 0）',
  `stored_bonus_transferable` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '赠金可转赠（红线，恒为 0）',
  `stored_filing_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '储值备案号（红线"需备案"）',
  `status` VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/ACTIVE/PAUSED/EXPIRED',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`campaign_no`),
  KEY `idx_1` (`tenant_id`,`status`,`valid_to`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='营销活动（§14.6）。储值只存规则与红线标志，不存可消费余额（G1 红线）。';

CREATE TABLE `promo_grant` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `grant_no` VARCHAR(32) NOT NULL COMMENT '发放编号',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `campaign_no` VARCHAR(32) NOT NULL COMMENT '活动编号',
  `subject_type` VARCHAR(16) NOT NULL COMMENT 'MCH 商户 / STORE 门店 / USER 消费者',
  `subject_no` VARCHAR(64) NOT NULL COMMENT '主体编号',
  `pay_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '关联支付单（幂等键一半）',
  `grant_amount_fen` BIGINT NOT NULL DEFAULT 0 COMMENT '本次优惠金额（分）',
  `points_earned` BIGINT NOT NULL DEFAULT 0 COMMENT '本次获得积分（不计入资金，不可兑现金）',
  `status` VARCHAR(16) NOT NULL DEFAULT 'GRANTED' COMMENT 'GRANTED/USED/EXPIRED/REVOKED',
  `used_at` DATETIME(3) NULL DEFAULT NULL COMMENT '核销时刻',
  `refunded_at` DATETIME(3) NULL DEFAULT NULL COMMENT '退款按分摊退券的时刻（第 3203 行）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`grant_no`),
  UNIQUE KEY `uk_2` (`tenant_id`,`campaign_no`,`pay_no`),
  KEY `idx_1` (`tenant_id`,`subject_no`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='券/积分发放与核销（§14.6）。uk_2 保证同一支付单不重复发放。';
