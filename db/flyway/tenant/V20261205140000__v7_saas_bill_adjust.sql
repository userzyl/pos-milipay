-- V14：账单争议调整单（07-7 §4.4 / BZ-20）
-- 争议成立只新增调整单，原账单保留、不置 VOID、不改金额。

CREATE TABLE `saas_bill_adjust` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system',
  `updated_by` VARCHAR(64) NULL,
  `trace_id` VARCHAR(64) NULL,
  `adjust_no` VARCHAR(32) NOT NULL COMMENT '调整单号',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `bill_no` VARCHAR(32) NOT NULL COMMENT '原账单号（不修改原单）',
  `amount` BIGINT NOT NULL COMMENT '调整金额（分，可负）',
  `reason` VARCHAR(255) NOT NULL COMMENT '争议原因',
  `status` VARCHAR(16) NOT NULL DEFAULT 'CONFIRMED' COMMENT 'PENDING / CONFIRMED',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`adjust_no`),
  KEY `idx_1` (`tenant_id`, `bill_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账单争议调整单：只追加，不改原账单';
