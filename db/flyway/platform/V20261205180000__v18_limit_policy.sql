-- V18：P1-12 #11 监管/渠道两层限额（16 §3 三层取严）
-- 与 source_capacity（号源层）、merchant_limit（商户层）一起由交易层取 min。
CREATE TABLE `limit_policy` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL COMMENT '修改人',
  `trace_id` VARCHAR(64) NULL COMMENT '追踪',
  `scope_type` VARCHAR(16) NOT NULL COMMENT 'REGULATOR / CHANNEL',
  `scope_ref` VARCHAR(64) NOT NULL COMMENT 'GLOBAL 或渠道编码',
  `single_limit` BIGINT NULL DEFAULT NULL COMMENT '单笔上限（分）',
  `daily_limit` BIGINT NULL DEFAULT NULL COMMENT '日累计上限（分）',
  `monthly_limit` BIGINT NULL DEFAULT NULL COMMENT '月累计上限（分）',
  `status` VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / DISABLED',
  `effective_from` DATETIME(3) NOT NULL COMMENT '生效时刻',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`scope_type`,`scope_ref`,`effective_from`),
  KEY `idx_1` (`scope_type`,`scope_ref`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='监管/渠道限额。交易层与号源、商户限额取 min。';
