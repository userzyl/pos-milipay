-- V109（S12 / 09 §9.12）：L0 通道商实体 channel_provider。
--
-- 覆盖 REQ R-3.2-01 / R-19-02：通道商（L1 上游转接合作方）为主数据，渠道
-- channel.upstream_code 指向本表 provider_no。本表为平台域只读主数据（B 类，
-- SHARED_READONLY），由平台维护，交易/对账代码只读。
--
-- 字段风格对齐 channel 主档（同批 audit 列 + version 乐观锁 + uk_1 编码唯一）。
-- 接口基线 = 该通道商约定的 API 基线（如"微信 APIv3/证书序列号 XXXX"），
-- 仅作备注性主数据，路由/适配器运行时不依赖本列。
--
-- 权限：channel.provider.read（列表）/ channel.provider.detail（详情），
--       平台端点 /v1/admin/channel-provider/*；授予平台租户内置 ADMIN
--       （对齐 V86/V87/V94/V98 写法：role_permission 用 INSERT IGNORE，
--       permission_code 由 uk_1(perm_code) 保证唯一）。
--
-- 回滚：
--   DELETE FROM role_permission WHERE perm_code IN
--     ('channel.provider.read','channel.provider.detail');
--   DELETE FROM permission_code WHERE perm_code IN
--     ('channel.provider.read','channel.provider.detail');
--   DROP TABLE channel_provider;

CREATE TABLE `channel_provider` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `provider_no` VARCHAR(32) NOT NULL COMMENT '通道商编号（channel.upstream_code 指向本列）',
  `provider_name` VARCHAR(64) NOT NULL COMMENT '名称',
  `status` VARCHAR(16) NOT NULL DEFAULT 'ONLINE' COMMENT 'ONLINE / OFFLINE / MAINTAIN',
  `api_baseline` VARCHAR(128) NULL DEFAULT NULL COMMENT '接口基线（约定的 API 版本/证书口径，备注性主数据）',
  `remark` VARCHAR(256) NULL DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`provider_no`),
  KEY `idx_1` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='L0 通道商主档（S12）：上游转接合作方，channel.upstream_code 指向本表。';

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('channel.provider.read','通道商列表','channel','provider','read','P-OP-12','/v1/admin/channel-provider/list','L1','PUBLISHED',NOW(3),'v109'),
  ('channel.provider.detail','通道商详情','channel','provider','detail','P-OP-12','/v1/admin/channel-provider/detail','L1','PUBLISHED',NOW(3),'v109');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v109', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('channel.provider.read','channel.provider.detail')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
