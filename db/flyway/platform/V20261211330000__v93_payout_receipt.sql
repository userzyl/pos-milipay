-- V93（S07）：划付退票原因与回单核对（不新增状态值，裁决 2）。
--
-- 回滚：
--   DROP TABLE payout_receipt;
--   ALTER TABLE payout_order DROP COLUMN failure_type;

ALTER TABLE `payout_order`
  ADD COLUMN `failure_type` VARCHAR(16) NULL DEFAULT NULL
      COMMENT '失败原因类：RETURNED=退票；其余沿用 fail_reason' AFTER `fail_reason`;

CREATE TABLE `payout_receipt` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `payout_no` VARCHAR(32) NOT NULL COMMENT '划付指令号',
  `matched` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '回单是否已核对：0=待核对',
  `received_at` DATETIME(3) NULL DEFAULT NULL COMMENT '回单到达时刻',
  `remark` VARCHAR(256) NULL DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`payout_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='划付回单核对（S07）';
