-- v18（S04 / 09 §9.4 ④①⑥）：W18 进件资料数据源补列 + 防重四要素哈希列 + 直连签约版本台账。
--
-- ① W18 数据源补列（applyment）：主体类型 / 法人证件（类型/号码/有效期/影像）/
--    联系人（姓名/手机/邮箱）/ 门店（名称/地址/影像）/ 客服电话 / 银行组补充列
--    （bank_address_code / bank_branch_id / bank_account_type）。
--    敏感字段一律 *_cipher（SecretCipher 加密，联调时经渠道公钥再加密，不落明文）。
-- ② 防重四要素（§6.5）：mch_profile / applyment 增加统一社会信用代码与法定代表人
--    证件号的确定性哈希列（SHA-256，不落明文），供跨商户查重走索引。
-- ③ 直连 reSign 版本化（§7.1.3）：direct_agreement_history 台账，每次换号/换版新落一行，
--    direct_profile 仅保留最新生效指向。
--
-- 回滚：
--   ALTER TABLE applyment
--     DROP INDEX idx_5, DROP INDEX idx_6,
--     DROP COLUMN organization_type, DROP COLUMN id_doc_type, DROP COLUMN id_doc_number_cipher,
--     DROP COLUMN id_doc_valid_from, DROP COLUMN id_doc_valid_to, DROP COLUMN id_doc_media_cipher,
--     DROP COLUMN contact_name, DROP COLUMN contact_phone_cipher, DROP COLUMN contact_email_cipher,
--     DROP COLUMN store_name, DROP COLUMN store_address, DROP COLUMN store_media_cipher,
--     DROP COLUMN service_phone, DROP COLUMN bank_address_code, DROP COLUMN bank_branch_id,
--     DROP COLUMN bank_account_type, DROP COLUMN credit_code_hash, DROP COLUMN legal_id_hash;
--   ALTER TABLE mch_profile DROP INDEX idx_4, DROP INDEX idx_5,
--     DROP COLUMN credit_code_hash, DROP COLUMN legal_id_hash;
--   DROP TABLE IF EXISTS direct_agreement_history;

ALTER TABLE `applyment`
  ADD COLUMN `organization_type` VARCHAR(16) NULL DEFAULT NULL
      COMMENT '主体类型（W18 organization_type；WxPay 枚举 4 位码，联调确认）' AFTER `operator`,
  ADD COLUMN `id_doc_type` VARCHAR(16) NULL DEFAULT NULL
      COMMENT '法人证件类型：IDENTIFICATION_TYPE_MAINLAND_IDCARD 等（W18）' AFTER `organization_type`,
  ADD COLUMN `id_doc_number_cipher` VARCHAR(1024) NULL DEFAULT NULL
      COMMENT '法人证件号码密文' AFTER `id_doc_type`,
  ADD COLUMN `id_doc_valid_from` DATETIME(3) NULL DEFAULT NULL
      COMMENT '法人证件有效期起' AFTER `id_doc_number_cipher`,
  ADD COLUMN `id_doc_valid_to` DATETIME(3) NULL DEFAULT NULL
      COMMENT '法人证件有效期止（长期填 9999-12-31）' AFTER `id_doc_valid_from`,
  ADD COLUMN `id_doc_media_cipher` VARCHAR(1024) NULL DEFAULT NULL
      COMMENT '法人证件影像 media_id（密文；渠道媒体上传回执）' AFTER `id_doc_valid_to`,
  ADD COLUMN `contact_name` VARCHAR(64) NULL DEFAULT NULL
      COMMENT '联系人姓名（W18 contact_info.name）' AFTER `id_doc_media_cipher`,
  ADD COLUMN `contact_phone_cipher` VARCHAR(1024) NULL DEFAULT NULL
      COMMENT '联系人手机密文（W18 contact_info.mobile）' AFTER `contact_name`,
  ADD COLUMN `contact_email_cipher` VARCHAR(1024) NULL DEFAULT NULL
      COMMENT '联系人邮箱密文（W18 contact_info.email）' AFTER `contact_phone_cipher`,
  ADD COLUMN `store_name` VARCHAR(128) NULL DEFAULT NULL
      COMMENT '门店名称（W18 store_info.store_name）' AFTER `contact_email_cipher`,
  ADD COLUMN `store_address` VARCHAR(256) NULL DEFAULT NULL
      COMMENT '门店地址（W18 store_info.store_address）' AFTER `store_name`,
  ADD COLUMN `store_media_cipher` VARCHAR(1024) NULL DEFAULT NULL
      COMMENT '门店影像 media_id（密文；W18 store_info.store_media_id）' AFTER `store_address`,
  ADD COLUMN `service_phone` VARCHAR(32) NULL DEFAULT NULL
      COMMENT '客服电话（W18 service_phone）' AFTER `store_media_cipher`,
  ADD COLUMN `bank_address_code` VARCHAR(16) NULL DEFAULT NULL
      COMMENT '开户行省市编码（W18 bank_account_info.bank_address_code）' AFTER `service_phone`,
  ADD COLUMN `bank_branch_id` VARCHAR(64) NULL DEFAULT NULL
      COMMENT '开户支行（W18 bank_account_info.bank_branch_id/bank_name，联调确认）' AFTER `bank_address_code`,
  ADD COLUMN `bank_account_type` VARCHAR(32) NULL DEFAULT NULL
      COMMENT '账户类型：BANK_ACCOUNT_TYPE_CORPORATE/PERSONAL（W18；空则按户名一致性推定）' AFTER `bank_branch_id`,
  ADD COLUMN `credit_code_hash` CHAR(64) NULL DEFAULT NULL
      COMMENT '统一社会信用代码 SHA-256（防重查重，不落明文，§6.5）' AFTER `bank_account_type`,
  ADD COLUMN `legal_id_hash` CHAR(64) NULL DEFAULT NULL
      COMMENT '法定代表人证件号 SHA-256（防重查重，不落明文，§6.5）' AFTER `credit_code_hash`,
  ADD KEY `idx_5` (`credit_code_hash`),
  ADD KEY `idx_6` (`legal_id_hash`);

ALTER TABLE `mch_profile`
  ADD COLUMN `credit_code_hash` CHAR(64) NULL DEFAULT NULL
      COMMENT '统一社会信用代码 SHA-256（跨商户防重查重，§6.5）' AFTER `canceled_at`,
  ADD COLUMN `legal_id_hash` CHAR(64) NULL DEFAULT NULL
      COMMENT '法定代表人证件号 SHA-256（跨商户防重查重，§6.5）' AFTER `credit_code_hash`,
  ADD KEY `idx_4` (`credit_code_hash`),
  ADD KEY `idx_5` (`legal_id_hash`);

CREATE TABLE `direct_agreement_history` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL COMMENT '链路追踪',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `mch_no` VARCHAR(32) NOT NULL COMMENT '直连商户号',
  `channel_code` VARCHAR(16) NOT NULL COMMENT '渠道',
  `channel_mch_no` VARCHAR(64) NOT NULL COMMENT '渠道侧自有商户号（历史交易按此追溯，§7.1.3）',
  `agreement_version` VARCHAR(32) NOT NULL COMMENT '协议版本',
  `effective_from` DATETIME(3) NOT NULL COMMENT '生效时刻',
  `expire_at` DATETIME(3) NULL DEFAULT NULL COMMENT '失效时刻',
  `operator` VARCHAR(64) NULL DEFAULT NULL COMMENT '经办人',
  `remark` VARCHAR(256) NULL DEFAULT NULL COMMENT '备注（如换号原因）',
  PRIMARY KEY (`id`),
  KEY `idx_1` (`tenant_id`, `mch_no`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='直连渠道签约版本台账：每次换号/换版新落一行，direct_profile 仅保留最新生效指向（§7.1.3）。';
