-- V59（P1 / B-20 / §14.2 第 3104–3114 行）：账龄分级停机。
--
-- 原实现只有租户六态（TRIAL/ACTIVE/ARREARS/FROZEN/CLOSED/REJECTED），
-- 没有"欠费到第几天该停什么"的档位概念，导致欠费只能粗暴改 FROZEN 或什么都不做。
--
-- 两条硬约束体现在表结构里：
--   1. 每次升降档写一条【不可修改】记录 → tenant_degrade_log 只有 insert，无 update/delete；
--   2. 升 L4 必须人工确认 → confirmed_by / confirmed_at 为 L4 必填（应用层校验）。

CREATE TABLE `tenant_degrade_level` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `level` VARCHAR(8) NOT NULL DEFAULT 'L0' COMMENT 'L0/L1/L2/L3/L4（§14.2 四档 + 正常）',
  `overdue_days` INT NOT NULL DEFAULT 0 COMMENT '逾期天数（唯一输入，第 3102 行）',
  `trigger_source` VARCHAR(16) NOT NULL DEFAULT 'AUTO' COMMENT 'AUTO 账期 / MANUAL 人工 / QUALIFICATION 资质到期 / PAYMENT 缴费',
  `basis` VARCHAR(256) NULL DEFAULT NULL COMMENT '定档依据（逾期天数/资质到期/人工理由）',
  `confirmed_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '升 L4 的人工确认人（L4 必填）',
  `confirmed_at` DATETIME(3) NULL DEFAULT NULL COMMENT '升 L4 的人工确认时刻',
  `effective_at` DATETIME(3) NOT NULL COMMENT '生效时刻',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`),
  KEY `idx_1` (`level`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户停机档位当前值。L1 不停任何能力，L2 只停新增，L3 停后台非资金写但交易不停，L4 只停新下单。';

CREATE TABLE `tenant_degrade_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `from_level` VARCHAR(8) NOT NULL COMMENT '变更前档位',
  `to_level` VARCHAR(8) NOT NULL COMMENT '变更后档位',
  `overdue_days` INT NOT NULL DEFAULT 0 COMMENT '定档时的逾期天数',
  `trigger` VARCHAR(16) NOT NULL COMMENT 'AUTO / MANUAL / PAYMENT',
  `basis` VARCHAR(256) NULL DEFAULT NULL COMMENT '依据',
  `operator` VARCHAR(64) NULL DEFAULT NULL COMMENT '操作人（AUTO 时写 SYSTEM）',
  `effective_at` DATETIME(3) NOT NULL COMMENT '生效时刻',
  PRIMARY KEY (`id`),
  KEY `idx_1` (`tenant_id`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='升降档流水，只增不改（第 3114 行"每次升降档写一条不可修改记录"）。';
