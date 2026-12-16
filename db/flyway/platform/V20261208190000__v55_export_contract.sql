-- V55（P0 B-21 / §3.12.3）：导出任务补齐有效期、幂等键、文件哈希与下载计数。
--
-- 原实现一律异步、无有效期/幂等/哈希/下载计数，导致：
--   1. 下载链接永久有效（§3.12.3 要求 7 天）；
--   2. 5 分钟内重复提交会重复生成文件（§3.12.3 幂等）；
--   3. 审计无法证明"导出的这份文件没被替换"（缺 file_hash）；
--   4. 二次下载不受控（缺 download_count）。
--
-- 说明：≤5000 行同步下载的阈值由应用层判断，不改表结构。

ALTER TABLE `export_task`
  ADD COLUMN `idempotency_key` CHAR(64) NULL DEFAULT NULL COMMENT '幂等键（筛选条件+操作人+5 分钟窗）' AFTER `filter_json`,
  ADD COLUMN `purpose` VARCHAR(128) NULL DEFAULT NULL COMMENT '导出用途' AFTER `idempotency_key`,
  ADD COLUMN `file_hash` CHAR(64) NULL DEFAULT NULL COMMENT '文件 SHA-256' AFTER `file_ref`,
  ADD COLUMN `expire_at` DATETIME(3) NULL DEFAULT NULL COMMENT '下载链接有效期（默认 7 天）' AFTER `file_hash`,
  ADD COLUMN `download_count` INT NOT NULL DEFAULT 0 COMMENT '下载次数' AFTER `expire_at`;

ALTER TABLE `export_task`
  ADD UNIQUE KEY `uk_1` (`tenant_id`,`idempotency_key`),
  ADD KEY `idx_3` (`expire_at`);
