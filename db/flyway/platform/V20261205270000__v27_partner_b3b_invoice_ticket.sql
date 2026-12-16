-- V27：B3b 返修（B3B-P2-1/P2-2/P2-3）。V26 不改，避免与已应用迁移重号。
-- 幂等：本地已有半迁移库（手工加过列/表）与空库均可重复执行（B3B-R2-P2-2）。
-- 1) 发票增加账期，绑定 settle_order.period；
-- 2) 工单回复消息表 ticket_message；
-- 3) 服务商工单回复权限码。

SET @db := DATABASE();
SET @has_period := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'invoice' AND COLUMN_NAME = 'period');
SET @ddl := IF(@has_period = 0,
  'ALTER TABLE `invoice` ADD COLUMN `period` VARCHAR(8) NULL DEFAULT NULL COMMENT ''账期（YYYYMM，绑定 settle_order.period；V27）'' AFTER `scope`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'invoice' AND INDEX_NAME = 'idx_3');
SET @ddl := IF(@has_idx = 0,
  'ALTER TABLE `invoice` ADD KEY `idx_3` (`tenant_id`,`period`)',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS `ticket_message` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL COMMENT '链路追踪',
  `message_no` VARCHAR(32) NOT NULL COMMENT '消息号',
  `ticket_no` VARCHAR(32) NOT NULL COMMENT '工单号',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `sender_type` VARCHAR(16) NOT NULL COMMENT 'PARTNER / PLATFORM',
  `sender_id` VARCHAR(64) NOT NULL COMMENT '发送人工号',
  `content` VARCHAR(2000) NOT NULL COMMENT '回复内容',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`message_no`),
  KEY `idx_1` (`tenant_id`,`ticket_no`,`id`),
  KEY `idx_2` (`ticket_no`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='工单回复消息。只增不改，按 tenant+ticket_no 隔离。';

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('sp.ticket.reply','服务商工单回复','sp','ticket','reply','P-SP-09','/v1/partner/tickets/reply','L2','PUBLISHED',NOW(3),'v27')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v27', NOW(3)
FROM `role` r
JOIN `permission_code` p ON p.perm_code = 'sp.ticket.reply'
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
