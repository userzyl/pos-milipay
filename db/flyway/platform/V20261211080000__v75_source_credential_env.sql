-- V75（M06）：凭证环境标记。非生产环境只取对应环境凭证，避免测试环境动生产商户的钱。
--
-- 存量凭证默认 PROD：即只会在生产被使用；沙箱联调需运营重录 SANDBOX 凭证。

ALTER TABLE `source_credential`
  ADD COLUMN `env` VARCHAR(8) NOT NULL DEFAULT 'PROD'
      COMMENT 'PROD / SANDBOX' AFTER `partner_mode`,
  ADD KEY `idx_3` (`tenant_id`, `source_no`, `env`, `status`);
