-- v15（P-D3）：applyment 增加渠道进件回执列与业务编号唯一键。
--
-- 回滚：先备份被回填的行，再
--   ALTER TABLE applyment DROP INDEX uk_2, DROP COLUMN business_code, DROP COLUMN channel_applyment_id,
--     DROP COLUMN channel_apply_state, DROP COLUMN channel_state_msg, DROP COLUMN sign_url_cipher,
--     DROP COLUMN audit_detail_json, DROP COLUMN sub_mchid_cipher, DROP COLUMN channel_receipt_at,
--     DROP COLUMN poll_cnt, DROP COLUMN next_poll_at;

ALTER TABLE `applyment`
  ADD COLUMN `business_code` VARCHAR(128) NULL DEFAULT NULL
      COMMENT '业务申请编号（微信 business_code；驳回重提沿用）' AFTER `operator`,
  ADD COLUMN `channel_applyment_id` VARCHAR(64) NULL DEFAULT NULL
      COMMENT '渠道申请单号' AFTER `business_code`,
  ADD COLUMN `channel_apply_state` VARCHAR(64) NULL DEFAULT NULL
      COMMENT '渠道原始状态码（APPLYMENT_STATE_*）' AFTER `channel_applyment_id`,
  ADD COLUMN `channel_state_msg` VARCHAR(256) NULL DEFAULT NULL
      COMMENT '渠道状态说明' AFTER `channel_apply_state`,
  ADD COLUMN `sign_url_cipher` VARCHAR(2048) NULL DEFAULT NULL
      COMMENT '签约链接（密文）' AFTER `channel_state_msg`,
  ADD COLUMN `audit_detail_json` TEXT NULL DEFAULT NULL
      COMMENT '驳回明细 JSON（field/field_name/reject_reason）' AFTER `sign_url_cipher`,
  ADD COLUMN `sub_mchid_cipher` VARCHAR(1024) NULL DEFAULT NULL
      COMMENT '渠道子商户号（密文）；仅 FINISHED 且返回时写入' AFTER `audit_detail_json`,
  ADD COLUMN `channel_receipt_at` DATETIME(3) NULL DEFAULT NULL
      COMMENT '渠道回执到达时刻' AFTER `sub_mchid_cipher`,
  ADD COLUMN `poll_cnt` INT NOT NULL DEFAULT 0
      COMMENT '轮询次数' AFTER `channel_receipt_at`,
  ADD COLUMN `next_poll_at` DATETIME(3) NULL DEFAULT NULL
      COMMENT '下次轮询时刻' AFTER `poll_cnt`,
  ADD UNIQUE KEY `uk_2` (`tenant_id`, `business_code`),
  ADD KEY `idx_4` (`step`, `next_poll_at`);
