-- V64（P1 / B-25 / §15.1 第 3213 行、§8.4 第 2344 行）：审批节点超时升级 + 路由灰度回退。
--
-- 粒度关键（实测纠正）：文档原文是"**节点**停留超 4 小时自动升级上级"，
-- 不是"单据停留"。approval_node 已是节点级表（node_no/approval_no/seq/role_code/decided_at，
-- UNIQUE KEY uk_1(approval_no,seq)，一个节点一行串行）。
-- 若把 escalated_at 加在 approval_order 上，多节点会签时第二个节点等 4 小时就会误触发
-- （因为单据 created_at 早于第二节点进入时刻）。所以必须加在 approval_node。

ALTER TABLE `approval_node`
  ADD COLUMN `entered_at` DATETIME(3) NULL DEFAULT NULL COMMENT '节点进入时刻（升级计时起点）；NULL 时回退用 created_at' AFTER `approver`,
  ADD COLUMN `escalated_at` DATETIME(3) NULL DEFAULT NULL COMMENT '升级时刻；非空表示已升级，防重复升级' AFTER `entered_at`,
  ADD COLUMN `escalate_to` VARCHAR(64) NULL DEFAULT NULL COMMENT '升级后的处理角色' AFTER `escalated_at`;

-- 存量节点回填进入时刻，避免历史单据升级计时起点为空。
UPDATE `approval_node` SET `entered_at` = `created_at` WHERE `entered_at` IS NULL;

CREATE TABLE `route_gray_release` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `release_no` VARCHAR(32) NOT NULL COMMENT '灰度发布号',
  `rule_code` VARCHAR(32) NOT NULL COMMENT '规则编码',
  `sp_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '服务商号；NULL 表示全平台',
  `stage_bp` INT NOT NULL DEFAULT 100 COMMENT '灰度档位基点：100=1% / 1000=10% / 5000=50% / 10000=全量（§8.4 第 2344 行）',
  `status` VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT / RUNNING / ROLLED_BACK / COMPLETED',
  `previous_release_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '回退目标（一键回退到上一版本）',
  `started_at` DATETIME(3) NULL DEFAULT NULL COMMENT '开始时刻',
  `rolled_back_at` DATETIME(3) NULL DEFAULT NULL COMMENT '回退时刻',
  `rollback_reason` VARCHAR(256) NULL DEFAULT NULL COMMENT '回退原因',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`release_no`),
  KEY `idx_1` (`rule_code`,`sp_no`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='路由灰度发布（§8.4）。只有灰度没有回退等于只减速不刹车，故必须有 previous_release_no 与 rollback。';
