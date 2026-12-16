-- V51（P0 B-02 / §4.12）：号源级凭证装配。
--
-- 背景：原实现按 channel_code 构造全局单例适配器、凭证取环境变量，
-- 同一渠道下不同服务商并发下单存在串号风险，也无法按号源轮换。
-- §4.12.2 明确「凭证作用域是号源，不是渠道、不是租户、不是应用」，
-- 因此凭证必须按 (tenant_id, source_no, credential_version) 三元组寻址。
--
-- 设计要点：
--   1. 密文列（*_cipher）只写不读，接口永不返回明文，查询只回末 4 位与到期日。
--   2. 双版本并存：轮换时新版本 PENDING、旧版本 ACTIVE，切换后旧版本 RETIRED 保留 180 天。
--   3. 版本链只增不改：每次轮换生成新行，不 UPDATE 历史行的密文。
--   4. tenant_id 首列参与唯一键（§3.8 数据隔离）。

CREATE TABLE `source_credential` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '归属租户（服务商）',
  `source_no` VARCHAR(32) NOT NULL COMMENT '号源标识',
  `channel_code` VARCHAR(16) NOT NULL COMMENT '渠道编码',
  `credential_version` VARCHAR(16) NOT NULL COMMENT '凭证版本号（轮换自增）',
  `status` VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / ACTIVE / RETIRED',
  `sp_mch_id_cipher` VARCHAR(512) NULL DEFAULT NULL COMMENT '微信服务商商户号密文 / 支付宝授权方',
  `sub_mch_id_cipher` VARCHAR(512) NULL DEFAULT NULL COMMENT '子商户号密文',
  `sp_app_id_cipher` VARCHAR(512) NULL DEFAULT NULL COMMENT '服务商 AppID 密文',
  `sub_app_id_cipher` VARCHAR(512) NULL DEFAULT NULL COMMENT '子 AppID 密文',
  `app_id_cipher` VARCHAR(512) NULL DEFAULT NULL COMMENT '支付宝 app_id 密文（非敏感，仍统一加密存储）',
  `app_auth_token_cipher` VARCHAR(1024) NULL DEFAULT NULL COMMENT '支付宝 ISV 授权令牌密文',
  `api_v3_key_cipher` VARCHAR(1024) NULL DEFAULT NULL COMMENT '微信 APIv3 密钥密文',
  `private_key_cipher` TEXT NULL DEFAULT NULL COMMENT '商户私钥密文',
  `serial_no_tail` CHAR(4) NULL DEFAULT NULL COMMENT '证书序列号末 4 位（展示用）',
  `public_key_cipher` TEXT NULL DEFAULT NULL COMMENT '平台公钥/证书密文',
  `app_cert_sn_cipher` VARCHAR(512) NULL DEFAULT NULL COMMENT '支付宝应用证书 SN 密文',
  `root_cert_sn_cipher` VARCHAR(512) NULL DEFAULT NULL COMMENT '支付宝根证书 SN 密文',
  `partner_mode` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '1=服务商模式（微信 /v3/pay/partner/*）',
  `expire_at` DATETIME(3) NULL DEFAULT NULL COMMENT '凭证/证书到期日',
  `effective_from` DATETIME(3) NOT NULL COMMENT '生效时刻',
  `retired_at` DATETIME(3) NULL DEFAULT NULL COMMENT '退役时刻（保留 180 天备查）',
  `approved_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '审批人（轮换必填）',
  `op_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '审批单号',
  `remark` VARCHAR(256) NULL DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`source_no`,`credential_version`),
  KEY `idx_1` (`tenant_id`,`source_no`,`status`),
  KEY `idx_2` (`expire_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='号源级渠道凭证。一号源一套凭证，禁止跨号源复用（§4.12.2）。';

-- 渠道接口地址：区分直连模式与微信服务商模式（/v3/pay/partner/*）。
-- 原 V50 只有一份路径，服务商模式无法表达，故补 mode 列并以 (channel, scene, mode) 唯一。
ALTER TABLE `channel_api_config`
  ADD COLUMN `mode` VARCHAR(16) NOT NULL DEFAULT 'DIRECT' COMMENT 'DIRECT / PARTNER' AFTER `scene_code`;

ALTER TABLE `channel_api_config`
  DROP INDEX `uk_1`;

ALTER TABLE `channel_api_config`
  ADD UNIQUE KEY `uk_1` (`channel_code`,`scene_code`,`mode`);

INSERT INTO `channel_api_config`
  (`channel_code`, `scene_code`, `mode`, `api_path`, `http_method`, `content_type`, `status`, `remark`) VALUES
  ('WXPAY', 'NATIVE',   'PARTNER', '/v3/pay/partner/transactions/native',   'POST', 'application/json', 'ENABLED', '服务商主扫'),
  ('WXPAY', 'MICROPAY', 'PARTNER', '/v3/pay/partner/transactions/jsapi',    'POST', 'application/json', 'ENABLED', '服务商被扫（付款码走 partner/jsapi 下单再扣款）'),
  ('WXPAY', 'JSAPI',    'PARTNER', '/v3/pay/partner/transactions/jsapi',    'POST', 'application/json', 'ENABLED', '服务商小程序/公众号'),
  ('WXPAY', 'H5',       'PARTNER', '/v3/pay/partner/transactions/h5',       'POST', 'application/json', 'ENABLED', '服务商 H5'),
  ('WXPAY', 'APP',      'PARTNER', '/v3/pay/partner/transactions/app',      'POST', 'application/json', 'ENABLED', '服务商 APP');
