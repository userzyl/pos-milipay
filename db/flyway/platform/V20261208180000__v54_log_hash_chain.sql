-- V54（P0 B-07 / §15.6.4、AUD-16）：日志哈希链 + 导出审计补齐。
--
-- 目标：操作与登录日志"只增不改不删"可被证明（写库带哈希链：前一条哈希 + 本条内容），
-- 导出审计补齐文档要求的用途、文件哈希、下载次数（§3.12.3 / §15.6.1）。
--
-- 设计：
--   - prev_hash / curr_hash 用 SHA-256 十六进制（64 字符）。
--   - 链按 (tenant_id) 分组；平台行 tenant_id 为 '0'。
--   - 哈希计算材料：prev_hash + log_no + operator + tenant_id + module + action
--     + target_ref + COALESCE(after_json,'') + created_at 的毫秒时间戳字符串。
--     刻意不含 before_json：变更前内容可能包含已脱敏字段，纳入会让校验随脱敏规则变化而断链。
--   - 历史行 prev_hash/curr_hash 为 NULL，视为"链起点之前"，校验时跳过而不是判破链。

ALTER TABLE `op_log`
  ADD COLUMN `prev_hash` CHAR(64) NULL DEFAULT NULL COMMENT '前一条哈希（链起点为空）' AFTER `trace_id`,
  ADD COLUMN `curr_hash` CHAR(64) NULL DEFAULT NULL COMMENT '本条哈希（SHA-256）' AFTER `prev_hash`;

ALTER TABLE `op_log`
  ADD KEY `idx_3` (`tenant_id`,`log_no`);

ALTER TABLE `login_log`
  ADD COLUMN `prev_hash` CHAR(64) NULL DEFAULT NULL COMMENT '前一条哈希（链起点为空）' AFTER `trace_id`,
  ADD COLUMN `curr_hash` CHAR(64) NULL DEFAULT NULL COMMENT '本条哈希（SHA-256）' AFTER `prev_hash`;

ALTER TABLE `login_log`
  ADD KEY `idx_3` (`tenant_id`,`id`);

ALTER TABLE `export_audit`
  ADD COLUMN `purpose` VARCHAR(128) NULL DEFAULT NULL COMMENT '导出用途（§15.6.1 强制项）' AFTER `scope`,
  ADD COLUMN `filter_snapshot` JSON NULL DEFAULT NULL COMMENT '筛选条件快照（便于复现）' AFTER `purpose`,
  ADD COLUMN `file_hash` CHAR(64) NULL DEFAULT NULL COMMENT '文件 SHA-256' AFTER `filter_snapshot`,
  ADD COLUMN `download_count` INT NOT NULL DEFAULT 0 COMMENT '下载次数（二次下载被计数）' AFTER `file_hash`;
