-- V88（P-D1 / 裁决 1）：商户 × 渠道 × 号源 映射台账。
--
-- 号源只保存服务商级凭证；商户级渠道身份（子商户号、子 AppID、支付宝授权令牌、
-- 报备/开通状态）落本表，避免同一号源下所有商户共用一个大商户号（红线 10）。
--
-- 唯一键说明：
--   uk_1 带 status，用于支持"旧行 EXPIRE/REVOKED + 新行 ACTIVE"的换绑留痕；
--   首列 tenant_id（商户租户，按模型等于 mch_no）。
--   uk_2 保证同一渠道下同一子商户号只能归属一个商户（跨租户防串号）。
--
-- 回滚：DROP TABLE channel_merchant_mapping; 并删除两个权限码及其授予。

CREATE TABLE `channel_merchant_mapping` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '商户租户（按模型等于 mch_no）',
  `mch_no` VARCHAR(32) NOT NULL COMMENT '商户号',
  `sp_no` VARCHAR(32) NOT NULL DEFAULT '0' COMMENT '所属服务商；直连为 0',
  `channel_code` VARCHAR(16) NOT NULL COMMENT '渠道编码',
  `source_no` VARCHAR(64) NOT NULL COMMENT '号源',
  `channel_merchant_id_cipher` VARCHAR(1024) NOT NULL COMMENT '渠道商户号密文（微信 sub_mchid / 支付宝授权方 PID）',
  `channel_merchant_id_hash` CHAR(64) NOT NULL COMMENT '盲索引 HMAC-SHA256(channel_code|id)',
  `sub_appid` VARCHAR(64) NULL DEFAULT NULL COMMENT '子 AppID（微信 sub_appid）',
  `auth_app_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '授权方 AppID（支付宝 auth_app_id）',
  `applyment_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '渠道进件申请单号',
  `out_request_no` VARCHAR(128) NULL DEFAULT NULL COMMENT '业务申请编号（微信 business_code）',
  `report_status` VARCHAR(32) NOT NULL DEFAULT 'UNSUBMITTED' COMMENT '报备/开通九态',
  `channel_apply_state` VARCHAR(64) NULL DEFAULT NULL COMMENT '渠道原始状态码',
  `scenes_json` TEXT NULL COMMENT '已开通场景 JSON 数组',
  `app_auth_token_cipher` VARCHAR(2048) NULL DEFAULT NULL COMMENT '支付宝授权令牌密文',
  `app_refresh_token_cipher` VARCHAR(2048) NULL DEFAULT NULL COMMENT '支付宝刷新令牌密文',
  `token_status` VARCHAR(16) NULL DEFAULT NULL COMMENT 'VALID / INVALID / REVOKED',
  `token_issued_at` DATETIME(3) NULL DEFAULT NULL COMMENT '令牌签发时刻',
  `token_refreshed_at` DATETIME(3) NULL DEFAULT NULL COMMENT '令牌刷新时刻',
  `token_re_expires_at` DATETIME(3) NULL DEFAULT NULL COMMENT '刷新令牌到期时刻',
  `effective_from` DATETIME(3) NOT NULL COMMENT '生效时刻',
  `expire_at` DATETIME(3) NULL DEFAULT NULL COMMENT '失效时刻',
  `status` VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / EXPIRED / REVOKED',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`channel_code`,`source_no`,`status`),
  UNIQUE KEY `uk_2` (`channel_code`,`channel_merchant_id_hash`),
  KEY `idx_1` (`sp_no`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户×渠道×号源映射台账（P-D1）';

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('merchant.channelmapping.read','渠道子商户映射查询','merchant','channelmapping','read','P-OP-03','/v1/admin/channel-mapping','L2','PUBLISHED',NOW(3),'v88'),
  ('merchant.channelmapping.write','渠道子商户映射建档','merchant','channelmapping','write','P-OP-03','/v1/admin/channel-mapping','L3','PUBLISHED',NOW(3),'v88');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v88', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('merchant.channelmapping.read','merchant.channelmapping.write')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
