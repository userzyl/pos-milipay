-- V11（P2 / B-29 / §3.10 第 555–569 行）：白标三级逐字段继承与自有域绑定。
--
-- 三条硬规则体现在表结构里：
--   1. 取值顺序唯一：三级 → 二级 → 一级，【逐字段继承】——商户只改 Logo 时主题色仍取服务商的，
--      不回落到平台默认。所以列全部可空，空 = 继承上一层（NULL 与"空字符串"语义分开）。
--   2. 合规文案任何层级不可覆盖 → 表里根本没有合规列，从结构上禁止写入。
--   3. 渠道回调永不用租户域 → callback_host 只允许平台主域，由应用层校验并留痕。
--
-- 域名四步：归属证明 → 解析指向 → 证书签发 → 人工审核，缺一不可，状态机落在 verify_step。

CREATE TABLE `tenant_white_label` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `level` VARCHAR(8) NOT NULL COMMENT 'PLATFORM 一级 / SP 二级 / MCH 三级（第 559–563 行）',
  `owner_no` VARCHAR(32) NOT NULL COMMENT '该级主体编号；PLATFORM 固定为 0',
  `logo_url` VARCHAR(512) NULL DEFAULT NULL COMMENT 'Logo；NULL = 继承上一层',
  `theme_color` VARCHAR(16) NULL DEFAULT NULL COMMENT '主题色 #RRGGBB；NULL = 继承上一层',
  `login_copy` VARCHAR(256) NULL DEFAULT NULL COMMENT '登录页文案；仅一级可配',
  `help_entry` VARCHAR(256) NULL DEFAULT NULL COMMENT '帮助入口；仅一级可配',
  `service_phone` VARCHAR(32) NULL DEFAULT NULL COMMENT '客服电话；二级起可配',
  `agreement_url` VARCHAR(512) NULL DEFAULT NULL COMMENT '协议链接；二级起可配（不含合规声明）',
  `store_name` VARCHAR(128) NULL DEFAULT NULL COMMENT '门店名；仅三级可配',
  `receipt_title` VARCHAR(128) NULL DEFAULT NULL COMMENT '小票抬头；仅三级可配',
  `cashier_logo_url` VARCHAR(512) NULL DEFAULT NULL COMMENT '收银台 Logo；仅三级可配',
  `sub_domain` VARCHAR(128) NULL DEFAULT NULL COMMENT '租户子域（与租户一对一）',
  `custom_domain` VARCHAR(255) NULL DEFAULT NULL COMMENT '租户自有域（需四步校验）',
  `domain_verify_step` VARCHAR(24) NULL DEFAULT NULL COMMENT 'NONE/OWNERSHIP/DNS/CERT/REVIEW 已完成到哪一步',
  `domain_verified_at` DATETIME(3) NULL DEFAULT NULL COMMENT '四步全部完成的时刻',
  `enabled` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否开通白标；未开通不显示自有域配置入口（第 565 行）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`level`,`owner_no`),
  UNIQUE KEY `uk_2` (`sub_domain`),
  UNIQUE KEY `uk_3` (`custom_domain`),
  KEY `idx_1` (`tenant_id`,`level`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='白标（§3.10）。列全可空=逐字段继承上一层；合规列不存在=任何层级不可覆盖。';

CREATE TABLE `tenant_domain_binding` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `domain` VARCHAR(255) NOT NULL COMMENT '域名',
  `domain_type` VARCHAR(16) NOT NULL COMMENT 'SUB 租户子域 / CUSTOM 租户自有域 / CALLBACK 渠道回调（只允许平台主域）',
  `verify_step` VARCHAR(24) NOT NULL DEFAULT 'NONE' COMMENT 'OWNERSHIP/DNS/CERT/REVIEW（第 567 行四步）',
  `ownership_proof` VARCHAR(512) NULL DEFAULT NULL COMMENT '归属证明材料引用',
  `dns_checked_at` DATETIME(3) NULL DEFAULT NULL COMMENT '解析指向校验时刻',
  `cert_issued_at` DATETIME(3) NULL DEFAULT NULL COMMENT '证书签发时刻',
  `cert_expire_at` DATETIME(3) NULL DEFAULT NULL COMMENT '证书到期时刻',
  `reviewed_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '人工审核人',
  `reviewed_at` DATETIME(3) NULL DEFAULT NULL COMMENT '人工审核时刻',
  `status` VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/VERIFIED/REJECTED/EXPIRED',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`domain`),
  KEY `idx_1` (`tenant_id`,`domain_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='域名绑定（§3.10 第 567 行四步）。渠道回调用 CALLBACK 类型且只能是平台主域。';
