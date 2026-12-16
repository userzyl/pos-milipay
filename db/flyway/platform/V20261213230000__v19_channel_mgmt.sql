-- V19（§4.10.1–§4.10.5 / §4.8 / §4.3 / §4.12.4）：渠道与号源管理补全。
--
-- 本文件只做新增列与新增表，不修改、不删除历史列；历史数据通过 UPDATE 回填。
-- 目录按仓库现状落在 db/flyway/platform（现有最新迁移为 V20261213220000__v113）。
-- 回滚：见文件末尾逐条 ALTER/DROP（仅开发环境使用）。

-- ---------- 1. channel：§4.10.1 新建渠道必填项 ----------
ALTER TABLE `channel`
  ADD COLUMN `access_mode` VARCHAR(16) NOT NULL DEFAULT 'DIRECT'
      COMMENT '接入模式：DIRECT 直签 / TRANSIT 上游转接' AFTER `coop_level`,
  ADD COLUMN `merchant_no` VARCHAR(64) NULL DEFAULT NULL
      COMMENT '归属通道商（签约主体）' AFTER `access_mode`,
  ADD COLUMN `adapter_impl` VARCHAR(64) NULL DEFAULT NULL
      COMMENT 'SPI 适配器实现标识；空 = 未实现' AFTER `merchant_no`,
  ADD COLUMN `adapter_ready` TINYINT(1) NOT NULL DEFAULT 0
      COMMENT '适配器是否已实现；false 时禁止新建号源' AFTER `adapter_impl`,
  ADD COLUMN `default_cost_version` VARCHAR(32) NULL DEFAULT NULL
      COMMENT '默认成本版本' AFTER `adapter_ready`,
  ADD COLUMN `maintain_window` VARCHAR(128) NULL DEFAULT NULL
      COMMENT '默认维护窗口（展示用）' AFTER `default_cost_version`,
  ADD COLUMN `settle_mode` VARCHAR(16) NULL DEFAULT NULL
      COMMENT '结算方式：T1 / D1 / D0 / T+N' AFTER `maintain_window`,
  ADD COLUMN `api_version` VARCHAR(16) NULL DEFAULT NULL
      COMMENT '接口配置版本（展示用）' AFTER `settle_mode`;

-- 存量回填：直签 → DIRECT，转接 → TRANSIT；已实现的微信/支付宝适配器标就绪。
UPDATE `channel`
   SET `access_mode` = CASE WHEN `coop_level` = 'L0' THEN 'DIRECT' ELSE 'TRANSIT' END
 WHERE `access_mode` IS NULL OR `access_mode` = '';
UPDATE `channel`
   SET `adapter_ready` = 1
 WHERE `channel_code` IN ('WXPAY', 'ALIPAY');

-- ---------- 2. source：§4.10.2 新建/编辑/列表 + §4.10.3 批量摘路由 ----------
ALTER TABLE `source`
  ADD COLUMN `sp_no` VARCHAR(32) NULL DEFAULT NULL
      COMMENT '归属服务商号；为空时按 owner_tenant_id 兜底' AFTER `owner_tenant_id`,
  ADD COLUMN `region_tag` VARCHAR(32) NULL DEFAULT NULL
      COMMENT '区域标签；号源唯一性按 服务商+渠道+区域 判定' AFTER `channel_code`,
  ADD COLUMN `credential_ref` VARCHAR(64) NULL DEFAULT NULL
      COMMENT '凭证引用（凭证作用域是号源）' AFTER `region_tag`,
  ADD COLUMN `route_disabled` TINYINT(1) NOT NULL DEFAULT 0
      COMMENT '批量摘路由标记；1 = 不进入路由候选集' AFTER `status`;

UPDATE `source` SET `sp_no` = `owner_tenant_id`
 WHERE `sp_no` IS NULL OR `sp_no` = '';

-- ---------- 3. source_capacity：§4.3 容量变更生效时点与审批留痕 ----------
ALTER TABLE `source_capacity`
  ADD COLUMN `effective_from` DATETIME(3) NULL DEFAULT NULL
      COMMENT '本次限额变更生效时间；常规变更次日 00:00，临时提额即时' AFTER `warn_threshold`,
  ADD COLUMN `audit_by` VARCHAR(64) NULL DEFAULT NULL
      COMMENT '操作人' AFTER `effective_from`,
  ADD COLUMN `audit_no` VARCHAR(64) NULL DEFAULT NULL
      COMMENT '审批单号' AFTER `audit_by`;

-- ---------- 4. source_param：§4.10.2 编辑关单时长 ----------
ALTER TABLE `source_param`
  ADD COLUMN `close_seconds` INT NULL DEFAULT NULL
      COMMENT '关单时长（秒）；NULL = 渠道默认' AFTER `retry_times`;

-- ---------- 5. source_scene：§4.3 场景三态 ----------
-- 原 VARCHAR(8) 放不下 APPLIED_PENDING_RECEIPT（23 字符）。
ALTER TABLE `source_scene`
  MODIFY COLUMN `apply_status` VARCHAR(32) NOT NULL DEFAULT 'NONE'
      COMMENT '开通状态：NONE / APPLIED_PENDING_RECEIPT / OPENED（以渠道回执为唯一依据）';

-- ---------- 6. source_status_log：§4.10.2 状态流转记录 ----------
CREATE TABLE IF NOT EXISTS `source_status_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `source_no` VARCHAR(32) NOT NULL COMMENT '号源号',
  `from_status` VARCHAR(16) NULL DEFAULT NULL COMMENT '变更前状态',
  `to_status` VARCHAR(16) NOT NULL COMMENT '变更后状态',
  `operator` VARCHAR(64) NULL DEFAULT NULL COMMENT '操作人',
  `reason` VARCHAR(256) NULL DEFAULT NULL COMMENT '变更原因（前端 changeSourceStatus 已传）',
  `impact_count` BIGINT NOT NULL DEFAULT 0 COMMENT '影响单量（变更时在途笔数）',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  PRIMARY KEY (`id`),
  KEY `idx_1` (`source_no`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='号源状态流转记录（§4.10.2）。只增不改，用于回答“谁在什么时候因为什么改了这个号源”。';

-- ---------- 7. source_migration：§4.8 号源迁移/换绑单 ----------
CREATE TABLE IF NOT EXISTS `source_migration` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `migration_no` VARCHAR(32) NOT NULL COMMENT '迁移单号',
  `source_no` VARCHAR(32) NOT NULL COMMENT '原号源',
  `channel_code` VARCHAR(16) NOT NULL COMMENT '渠道（迁移不换渠道）',
  `from_owner_tenant_id` VARCHAR(32) NOT NULL COMMENT '原归属租户',
  `from_sp_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '原归属服务商号',
  `target_sp_no` VARCHAR(32) NOT NULL COMMENT '目标服务商号',
  `initiator` VARCHAR(64) NULL DEFAULT NULL COMMENT '发起人',
  `reason` VARCHAR(256) NOT NULL COMMENT '迁移原因',
  `effective_at` DATETIME(3) NULL DEFAULT NULL COMMENT '生效时间（审批通过时写入）',
  `affected_order_count` BIGINT NOT NULL DEFAULT 0 COMMENT '影响订单数（发起时在途）',
  `status` VARCHAR(24) NOT NULL DEFAULT 'PENDING_APPROVAL'
      COMMENT 'PENDING_APPROVAL / APPROVED / REJECTED / CANCELLED',
  `approver` VARCHAR(64) NULL DEFAULT NULL COMMENT '审批人',
  `approved_at` DATETIME(3) NULL DEFAULT NULL COMMENT '审批时间',
  `channel_reapply_status` VARCHAR(32) NOT NULL DEFAULT 'PENDING_REAPPLY'
      COMMENT '渠道重报备状态；真实回执未接入前置 PENDING_REAPPLY，禁止伪造成功',
  `remark` VARCHAR(512) NULL DEFAULT NULL COMMENT '备注（含未实现渠道动作说明）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`migration_no`),
  KEY `idx_1` (`source_no`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='号源迁移/换绑单（§4.8）。归属变更只能经审批执行，不允许原地改 owner_tenant_id。';

-- 回滚（开发环境）：
-- DROP TABLE IF EXISTS `source_migration`;
-- DROP TABLE IF EXISTS `source_status_log`;
-- ALTER TABLE `source_scene` MODIFY COLUMN `apply_status` VARCHAR(8) NOT NULL DEFAULT 'NONE';
-- ALTER TABLE `source_param` DROP COLUMN `close_seconds`;
-- ALTER TABLE `source_capacity` DROP COLUMN `audit_no`, DROP COLUMN `audit_by`, DROP COLUMN `effective_from`;
-- ALTER TABLE `source` DROP COLUMN `route_disabled`, DROP COLUMN `credential_ref`, DROP COLUMN `region_tag`, DROP COLUMN `sp_no`;
-- ALTER TABLE `channel` DROP COLUMN `api_version`, DROP COLUMN `settle_mode`, DROP COLUMN `maintain_window`,
--   DROP COLUMN `default_cost_version`, DROP COLUMN `adapter_ready`, DROP COLUMN `adapter_impl`,
--   DROP COLUMN `merchant_no`, DROP COLUMN `access_mode`;
