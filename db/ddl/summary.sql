-- summary / V7 v7_report (5 tables)

CREATE TABLE `rpt_trade_daily` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL COMMENT '链路追踪',
  `stat_date` DATE NOT NULL COMMENT '统计日',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `mch_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '商户（平台级为空）',
  `channel_code` VARCHAR(16) NULL DEFAULT NULL COMMENT '渠道',
  `txn_cnt` INT NOT NULL DEFAULT 0 COMMENT '交易笔数',
  `txn_amount` BIGINT NOT NULL DEFAULT 0 COMMENT '交易额（分）',
  `refund_cnt` INT NOT NULL DEFAULT 0 COMMENT '退款笔数',
  `refund_amount` BIGINT NOT NULL DEFAULT 0 COMMENT '退款额（分）',
  `success_rate` DECIMAL(5,2) NULL DEFAULT NULL COMMENT '成功率（%）',
  PRIMARY KEY (`id`,`stat_date`),
  UNIQUE KEY `uk_1` (`stat_date`,`tenant_id`,`mch_no`,`channel_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='rpt_trade_daily'
PARTITION BY RANGE COLUMNS(`stat_date`) (
  PARTITION p202612 VALUES LESS THAN ('2027-01-01'),
  PARTITION pmax VALUES LESS THAN (MAXVALUE)
);

CREATE TABLE `rpt_profit_daily` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL COMMENT '链路追踪',
  `stat_date` DATE NOT NULL COMMENT '统计日',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `sp_no` VARCHAR(32) NOT NULL COMMENT '服务商',
  `level` TINYINT NULL DEFAULT NULL COMMENT '层级',
  `gross` BIGINT NOT NULL DEFAULT 0 COMMENT '计基交易额（分）',
  `fee` BIGINT NOT NULL DEFAULT 0 COMMENT '手续费（分）',
  `profit_amount` BIGINT NOT NULL DEFAULT 0 COMMENT '分润额（分）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`stat_date`,`tenant_id`,`sp_no`,`level`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='rpt_profit_daily';

CREATE TABLE `rpt_recon_daily` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL COMMENT '链路追踪',
  `stat_date` DATE NOT NULL COMMENT '账期日',
  `channel_code` VARCHAR(16) NOT NULL COMMENT '渠道',
  `batch_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '最终轮次批次',
  `matched_cnt` INT NOT NULL DEFAULT 0 COMMENT '一致笔数',
  `diff_cnt` INT NOT NULL DEFAULT 0 COMMENT '差异笔数',
  `diff_amount` BIGINT NOT NULL DEFAULT 0 COMMENT '差异金额（分）',
  `closed` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否关闭',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`stat_date`,`channel_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='rpt_recon_daily';

CREATE TABLE `rpt_tenant_daily` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL COMMENT '链路追踪',
  `stat_date` DATE NOT NULL COMMENT '统计日',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `plan_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '套餐',
  `txn_cnt` INT NOT NULL DEFAULT 0 COMMENT '交易笔数',
  `usage_pct` DECIMAL(5,2) NULL DEFAULT NULL COMMENT '套餐用量占比（%）',
  `arrears` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否欠费',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`stat_date`,`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='rpt_tenant_daily';

CREATE TABLE `rpt_source_health` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL COMMENT '链路追踪',
  `stat_date` DATE NOT NULL COMMENT '统计日',
  `source_no` VARCHAR(32) NOT NULL COMMENT '号源',
  `channel_code` VARCHAR(16) NOT NULL COMMENT '渠道',
  `success_rate` DECIMAL(5,2) NULL DEFAULT NULL COMMENT '成功率（%）',
  `avg_cost_ms` INT NULL DEFAULT NULL COMMENT '平均耗时（毫秒）',
  `unknown_ratio` DECIMAL(5,2) NULL DEFAULT NULL COMMENT '未知态占比（%）',
  `fail_top5` JSON NULL DEFAULT NULL COMMENT '失败原因 Top5',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`stat_date`,`source_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='rpt_source_health';
