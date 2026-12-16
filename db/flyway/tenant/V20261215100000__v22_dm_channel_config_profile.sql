-- V22：直连渠道配置升级为「一商户 × 多渠道 × 版本化 JSON」。
-- 背景：微信（V3/V2）、支付宝（公钥/证书）、银联、数币的凭据字段完全不同，
--       固定列（appid/api_key/sign_type…）无法承载，改为 channel_code + config_version + config_json。
-- 回滚：本迁移不可逆（删除的列无法从 JSON 还原）；仅开发/测试环境可 DROP TABLE 重建。

ALTER TABLE `dm_channel_config`
  ADD COLUMN `config_version` VARCHAR(32) NOT NULL DEFAULT '' COMMENT '渠道配置版本：V3/V2/RSA2/CERT 等' AFTER `channel_code`,
  ADD COLUMN `config_json` TEXT NULL COMMENT '渠道专属配置 JSON；密钥字段接口只回掩码' AFTER `config_version`,
  DROP INDEX `uk_1`,
  DROP COLUMN `appid`,
  DROP COLUMN `sub_appid`,
  DROP COLUMN `api_key_secret`,
  DROP COLUMN `sign_type`,
  DROP COLUMN `cert_expire_at`,
  DROP COLUMN `notify_url`,
  ADD UNIQUE KEY `uk_2` (`tenant_id`, `mch_no`, `channel_code`);
