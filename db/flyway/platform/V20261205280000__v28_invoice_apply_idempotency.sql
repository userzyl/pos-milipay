-- V28：B3b R2 发票申请幂等键（B3B-R2-P2-1）。
-- 幂等：半迁移库已手工加列/索引时重复执行不报错。

SET @db := DATABASE();
SET @has_request_no := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'invoice' AND COLUMN_NAME = 'request_no');
SET @ddl := IF(@has_request_no = 0,
  'ALTER TABLE `invoice` ADD COLUMN `request_no` VARCHAR(64) NULL DEFAULT NULL COMMENT ''申请幂等键（同租户唯一；V28）'' AFTER `period`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_uk := (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'invoice' AND INDEX_NAME = 'uk_2');
SET @ddl := IF(@has_uk = 0,
  'ALTER TABLE `invoice` ADD UNIQUE KEY `uk_2` (`tenant_id`,`request_no`)',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
