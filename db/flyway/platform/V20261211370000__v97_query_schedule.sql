-- V97（S06）：按单查单梯度计划。回滚：DROP TABLE query_schedule;

CREATE TABLE `query_schedule` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `version` INT NOT NULL DEFAULT 0,
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system',
  `updated_by` VARCHAR(64) NULL,
  `trace_id` VARCHAR(64) NULL,
  `tenant_id` VARCHAR(32) NOT NULL,
  `pay_no` VARCHAR(32) NOT NULL,
  `scene_kind` VARCHAR(16) NULL,
  `attempt_no` INT NOT NULL DEFAULT 1,
  `stage` INT NOT NULL DEFAULT 0,
  `next_query_at` DATETIME(3) NULL,
  `exhausted` TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`pay_no`),
  KEY `idx_1` (`next_query_at`,`exhausted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='按单查单梯度计划（S06）';
