-- V8：CHN-05 进件单落渠道与号源，支撑“同渠道跨服务商查重”与“原号源 + 渠道侧子商户号”提示。
ALTER TABLE `applyment`
  ADD COLUMN `channel_code` VARCHAR(16) NULL DEFAULT NULL COMMENT '进件渠道' AFTER `sp_no`,
  ADD COLUMN `source_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '绑定号源' AFTER `channel_code`,
  ADD KEY `idx_3` (`channel_code`, `mch_no`);
