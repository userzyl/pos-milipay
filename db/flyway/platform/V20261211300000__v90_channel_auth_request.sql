-- V90（F15 阶段 2）：支付宝授权请求台账 + 授权令牌管理权限码。
--
-- 回滚：DROP TABLE channel_auth_request; 删除 channel.authtoken.write 权限码及授予。

CREATE TABLE `channel_auth_request` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '商户租户（= mch_no）',
  `mch_no` VARCHAR(32) NOT NULL COMMENT '商户号',
  `sp_no` VARCHAR(32) NOT NULL DEFAULT '0' COMMENT '服务商号',
  `channel_code` VARCHAR(16) NOT NULL DEFAULT 'ALIPAY' COMMENT '渠道编码',
  `source_no` VARCHAR(64) NOT NULL COMMENT '号源',
  `auth_request_no` VARCHAR(64) NOT NULL COMMENT '授权请求号（不可推测）',
  `redirect_uri` VARCHAR(512) NOT NULL COMMENT '回调地址（须与应用配置一致）',
  `status` VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / EXCHANGED / EXPIRED / REVOKED',
  `expire_at` DATETIME(3) NOT NULL COMMENT '授权码有效截止（24 小时）',
  `app_auth_code_cipher` VARCHAR(2048) NULL DEFAULT NULL COMMENT '授权码密文（一次有效）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`auth_request_no`),
  KEY `idx_1` (`mch_no`,`channel_code`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付宝授权请求（F15 阶段 2）';

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('channel.authtoken.write','支付宝授权发起/刷新/失效','channel','authtoken','write','P-OP-03','/v1/admin/channel-auth','L3','PUBLISHED',NOW(3),'v90');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, 'channel.authtoken.write', 'v90', NOW(3)
FROM `role` r
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
