-- V69（M03 + F16）：微信完整证书序列号/支付公钥、支付宝公钥证书模式。
--
-- 存量只有 serial_no_tail（末 4 位），无法补全；上线检查需对每个微信号源重录一次完整序列号。
-- env 列已由 V75 增加，本迁移不重复添加。

ALTER TABLE `source_credential`
  ADD COLUMN `serial_no_cipher` VARCHAR(128) NULL DEFAULT NULL
      COMMENT '完整商户API证书序列号（密文）' AFTER `public_key_cipher`,
  ADD COLUMN `wx_public_key_id` VARCHAR(64) NULL DEFAULT NULL
      COMMENT '微信支付公钥ID（PUB_KEY_ID_…）；公钥模式验签用' AFTER `serial_no_cipher`,
  ADD COLUMN `sign_mode` VARCHAR(16) NOT NULL DEFAULT 'PUBLIC_KEY'
      COMMENT '签名模式：微信 PUB_KEY/CERT；支付宝 PUBLIC_KEY/PUBLIC_CERT' AFTER `wx_public_key_id`,
  ADD COLUMN `app_public_cert_cipher` TEXT NULL DEFAULT NULL
      COMMENT '应用公钥证书（PEM 密文）；支付宝证书模式' AFTER `sign_mode`,
  ADD COLUMN `alipay_public_cert_cipher` TEXT NULL DEFAULT NULL
      COMMENT '支付宝公钥证书（PEM 密文）；支付宝证书模式验签' AFTER `app_public_cert_cipher`,
  ADD COLUMN `alipay_root_cert_cipher` TEXT NULL DEFAULT NULL
      COMMENT '支付宝根证书链（PEM 密文）；计算 alipay_root_cert_sn' AFTER `alipay_public_cert_cipher`;
