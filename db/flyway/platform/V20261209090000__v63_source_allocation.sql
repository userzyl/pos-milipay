-- V63（P1 / B-24 / §4.10.4 第 1081–1094 行）：号源分配管理。
--
-- 文档口径（原文逐条）：
--   1083 分配是【授权关系】不是字段拷贝，独立入口 / 独立审计 / 可回收；
--   1087 一号源只归一个服务商，改归属只能走迁移换绑，不允许直接改 owner_tenant_id；
--   1088 一商户可绑多号源；绑前校验类目/场景/商户限额 ≤ 号源剩余额度；
--   1089 应用 ↔ 号源 ↔ 商户三方必须一致；
--   1090 额度之和 ≤ 号源额度 ×（1 − 机动比例）；机动出厂默认 10%、按号源配置；
--        超额拒绝并展示"已分配/可分配/本次申请"三个数；
--   1091 回收前查在途与未结退款；有在途拒绝回收，给出在途笔数与金额；
--   1092 两视角视图；与路由决策日志对账，差异 > 1% 告警。
--
-- 为什么建在 platform 库：source 表在 platform（ddl/platform.sql:604，
-- TableRegistry 分类 RESOURCE_OWNED），分配关系依附于号源，同库才不跨库。
--
-- 【本轮已知边界】route_decision_log 在 tenant 库（TableRegistry 归类 TENANT_PRIVATE），
-- 平台侧无法遍历所有租户库做 1% 差异比对。因此本轮只落"分配快照"供租户侧上报聚合数，
-- 实时比对标 NOT_RUN，不得声称"已与路由决策日志对账"。

CREATE TABLE `source_allocation` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '商户所属租户',
  `source_no` VARCHAR(32) NOT NULL COMMENT '号源号',
  `mch_no` VARCHAR(32) NOT NULL COMMENT '商户号',
  `scene` VARCHAR(24) NULL DEFAULT NULL COMMENT '场景；NULL = 该号源全部场景',
  `allocated_fen` BIGINT NOT NULL DEFAULT 0 COMMENT '已分配额度（分）',
  `used_fen` BIGINT NOT NULL DEFAULT 0 COMMENT '已使用额度（分）',
  `status` VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / REVOKED',
  `granted_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '分配人',
  `granted_at` DATETIME(3) NULL DEFAULT NULL COMMENT '分配时刻',
  `revoked_at` DATETIME(3) NULL DEFAULT NULL COMMENT '回收时刻',
  `revoke_reason` VARCHAR(256) NULL DEFAULT NULL COMMENT '回收原因',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`source_no`,`mch_no`,`scene`),
  KEY `idx_1` (`source_no`,`status`),
  KEY `idx_2` (`tenant_id`,`mch_no`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='号源分配关系（§4.10.4）。授权关系而非字段拷贝，独立审计、可回收。';

CREATE TABLE `source_reserve_pool` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `source_no` VARCHAR(32) NOT NULL COMMENT '号源号',
  `total_quota_fen` BIGINT NOT NULL COMMENT '号源总额度（分），渠道给的硬顶',
  `reserve_ratio_bp` INT NOT NULL DEFAULT 1000 COMMENT '机动比例基点；出厂 1000 = 10%（第 1090 行）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`source_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='号源机动池（§4.10.4 第 1090 行）。留机动是可用性要求：全分完则新商户进件、临时提额、故障迁移都没余量。';

CREATE TABLE `source_allocation_snapshot` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `source_no` VARCHAR(32) NOT NULL COMMENT '号源号',
  `mch_no` VARCHAR(32) NOT NULL COMMENT '商户号',
  `allocated_fen` BIGINT NOT NULL DEFAULT 0 COMMENT '快照时的分配额度（分）',
  `snapshot_at` DATETIME(3) NOT NULL COMMENT '快照时刻',
  PRIMARY KEY (`id`),
  KEY `idx_1` (`source_no`,`snapshot_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='分配快照（供租户侧上报聚合数，与路由决策日志比对用）。平台侧无法遍历租户库，故实时比对 NOT_RUN。';
