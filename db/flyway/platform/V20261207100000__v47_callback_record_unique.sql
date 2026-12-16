-- V47：TRD-01/15 回调去重键修复（走 A：代码截 32 位，列宽不动，26 T-41 保持不变）。
-- callback_no 由 sha256(channel|eventId) 截取前 32 位十六进制，V4 建表即为 VARCHAR(32)。
-- 这里只补单列唯一键（命名 uk_callback_no，遵守 27 DS-03/DS-47 禁止编号名），
-- 保证同一渠道同一事件只落一条；callback_no 已含 channel，单列唯一即可。
ALTER TABLE `callback_record`
  ADD UNIQUE KEY `uk_callback_no` (`callback_no`);
