-- V72（M07）：真双人确认台账。资金类任务/对账处置必须有另一登录会话的人批准。
--
-- 不物理删除；过期由读取时置 EXPIRED。

CREATE TABLE `dual_confirmation` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `scene` VARCHAR(32) NOT NULL COMMENT '场景：JOB_EXECUTE / RECON_DIFF_HANDLE 等',
  `biz_key` VARCHAR(128) NOT NULL COMMENT '业务键',
  `summary` VARCHAR(256) NULL DEFAULT NULL COMMENT '摘要',
  `initiator` VARCHAR(64) NOT NULL COMMENT '发起人账号',
  `initiator_session` VARCHAR(64) NULL DEFAULT NULL COMMENT '发起会话',
  `status` VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / APPROVED / REJECTED / EXPIRED',
  `confirmer` VARCHAR(64) NULL DEFAULT NULL COMMENT '确认人账号',
  `confirmer_session` VARCHAR(64) NULL DEFAULT NULL COMMENT '确认会话',
  `decided_at` DATETIME(3) NULL DEFAULT NULL COMMENT '确认时间',
  `expire_at` DATETIME(3) NOT NULL COMMENT '过期时间',
  PRIMARY KEY (`id`),
  KEY `idx_1` (`scene`, `biz_key`, `status`),
  KEY `idx_2` (`status`, `expire_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='双人确认：发起与确认必须是不同账号/会话（M07）';
