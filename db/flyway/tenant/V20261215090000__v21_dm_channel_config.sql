-- V21：直连商户渠道接入配置（AppID / 密钥 / 签名类型 / 证书到期 / 回调地址）。
-- 设计要点：
--   1. 一商户一条（uk tenant_id + mch_no），密钥只写不读，接口只回掩码；
--   2. 归属走租赁户隔离（tenant_id 必填），平台查询显式带 tenant_id；
--   3. 回滚：DROP TABLE `dm_channel_config`（仅开发/测试环境可执行）。

CREATE TABLE IF NOT EXISTS `dm_channel_config` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `mch_no` VARCHAR(32) NOT NULL COMMENT '直连商户号',
  `channel_code` VARCHAR(32) NOT NULL DEFAULT 'WXPAY' COMMENT '渠道编码',
  `appid` VARCHAR(64) NOT NULL COMMENT '渠道 AppID',
  `sub_appid` VARCHAR(64) NULL DEFAULT NULL COMMENT '子 AppID（可选）',
  `api_key_secret` VARCHAR(512) NOT NULL DEFAULT '' COMMENT '接口密钥（只写不读，接口只回掩码）',
  `sign_type` VARCHAR(16) NOT NULL DEFAULT 'RSA' COMMENT '签名类型：RSA/SM2/MD5',
  `cert_expire_at` DATETIME(3) NULL DEFAULT NULL COMMENT '证书到期时间 UTC',
  `notify_url` VARCHAR(255) NULL DEFAULT NULL COMMENT '回调地址（必须 HTTPS）',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`, `mch_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='直连商户渠道接入配置：一商户一条，密钥只回掩码';
