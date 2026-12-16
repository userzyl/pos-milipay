-- v17（S04 / 09 §9.4 ⑤）：商户资质台账（§6.12.1 证照台账字段，一证一档）。
--
-- 字段按主文档 §6.12.1：资质类型 / 证件号码（密文+尾号）/ 证件名称 / 有效期起止 /
-- 发证机关 / 扫描件（对象存储引用）/ 审核状态（含驳回原因）/ 版本（换证新版本、旧版保留）/
-- 关联渠道。到期巡检（T-QUALIFICATION-EXPIRE）扫描 idx_2。
-- 平台账签页（平台/服务商全量查询）复用 idx_1/idx_2，无需平台库建表。
--
-- 回滚：
--   DROP TABLE IF EXISTS merchant_qualification;

CREATE TABLE `merchant_qualification` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL COMMENT '链路追踪',
  `qual_id` VARCHAR(32) NOT NULL COMMENT '资质档案号',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户（商户租户 = 商户号）',
  `mch_no` VARCHAR(32) NOT NULL COMMENT '商户号',
  `sp_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '归属服务商（直连为 0）',
  `qual_type` VARCHAR(32) NOT NULL
      COMMENT '资质类型（§6.12.2）：LICENSE 营业执照 / LEGAL_ID 法人身份证 / BASIC_ACCOUNT 开户许可 / FOOD_LICENSE 食品经营 / ICP_EDI 互联网许可 / SPECIAL_INDUSTRY 特殊行业 / STORE_PHOTO 门店照片',
  `cert_name` VARCHAR(128) NOT NULL COMMENT '证件名称（与证件一致）',
  `cert_no_cipher` VARCHAR(1024) NULL DEFAULT NULL
      COMMENT '证件号码密文（统一社会信用代码/身份证号；展示脱敏，只读不回显明文）',
  `cert_no_tail` CHAR(4) NULL DEFAULT NULL COMMENT '证件号码后 4 位（展示用）',
  `effective_from` DATETIME(3) NOT NULL COMMENT '有效期起',
  `expire_at` DATETIME(3) NULL DEFAULT NULL COMMENT '有效期止；长期证件填 9999-12-31（§6.12.3）',
  `issuer` VARCHAR(128) NULL DEFAULT NULL COMMENT '发证机关',
  `media_ref` VARCHAR(256) NOT NULL COMMENT '扫描件对象存储引用（正/反/多页逗号分隔，签名 URL 访问）',
  `status` VARCHAR(16) NOT NULL DEFAULT 'PENDING'
      COMMENT 'PENDING 待审 / APPROVED 通过 / REJECTED 驳回 / EXPIRED 已过期 / RETIRED 已换证保留',
  `reject_reason` VARCHAR(256) NULL DEFAULT NULL COMMENT '驳回原因（含驳回原因，§6.12.1）',
  `version_no` INT NOT NULL DEFAULT 1 COMMENT '版本；每次换证生成新版本，旧版 RETIRED 保留可回溯（§6.12.4）',
  `channel_codes` VARCHAR(128) NULL DEFAULT NULL COMMENT '关联渠道（该资质用于哪些渠道报备，逗号分隔）',
  `remark` VARCHAR(256) NULL DEFAULT NULL COMMENT '备注（长期有效人工核验标注等，§6.12.3）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`, `mch_no`, `qual_type`, `version_no`),
  KEY `idx_1` (`tenant_id`, `mch_no`, `status`),
  KEY `idx_2` (`status`, `expire_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='商户资质台账（§6.12 一证一档）：有有效期、有版本、会过期、影响可交易能力。';
