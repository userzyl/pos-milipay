-- V21：账号目录 / 租户自建角色版本 / 找回密码一次性令牌 / 我的视图 / 告警静默。
-- 依据：产品业务功能需求 §3.9、§3.11.2、§3.11.3、§3.11.5、§3.12.2、§15.5。
-- 只做新增，不修改历史迁移；回滚：删除本文件新增的表与列（见文件末注释）。

-- 1) 账号姓名：§3.11.3 列表列"姓名"，§3.11.2 新建必填"姓名"。
ALTER TABLE `sys_user`
  ADD COLUMN `real_name` VARCHAR(64) NULL DEFAULT NULL COMMENT '账号姓名（§3.11.2 新建必填）' AFTER `login_name`;

-- 2) 租户自建角色版本：§3.9 改权限生成新版本并留痕（改前/改后/改动人/影响账号数）。
CREATE TABLE IF NOT EXISTS `role_version` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `role_id` BIGINT UNSIGNED NOT NULL COMMENT '角色',
  `version_no` INT NOT NULL COMMENT '角色版本号（自增，从 1 开始）',
  `perm_codes_json` JSON NOT NULL COMMENT '本版本权限集合快照',
  `before_json` JSON NULL DEFAULT NULL COMMENT '改前权限集合',
  `after_json` JSON NULL DEFAULT NULL COMMENT '改后权限集合',
  `operator` VARCHAR(64) NOT NULL COMMENT '改动人',
  `affected_accounts` INT NOT NULL DEFAULT 0 COMMENT '影响账号数',
  `approval_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '审批单号',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`role_id`,`version_no`),
  KEY `idx_1` (`tenant_id`,`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户自建角色版本：改权限生成新版本并留痕（§3.9）';

-- 3) 找回密码一次性重置令牌：15 分钟有效、一次性；平台岗需第二管理员审批（§3.11.5）。
CREATE TABLE IF NOT EXISTS `password_reset_token` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `request_no` VARCHAR(32) NOT NULL COMMENT '找回申请号',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `user_no` VARCHAR(32) NOT NULL COMMENT '账号',
  `token_hash` CHAR(64) NOT NULL COMMENT '一次性令牌哈希（不落明文）',
  `expire_at` DATETIME(3) NOT NULL COMMENT '过期时间（15 分钟）',
  `used_at` DATETIME(3) NULL DEFAULT NULL COMMENT '使用时间（一次性）',
  `approver` VARCHAR(64) NULL DEFAULT NULL COMMENT '平台岗第二管理员审批人',
  `request_ip` VARCHAR(45) NULL DEFAULT NULL COMMENT '申请来源 IP',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`request_no`),
  UNIQUE KEY `uk_2` (`token_hash`),
  KEY `idx_1` (`tenant_id`,`user_no`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='找回密码一次性令牌：15 分钟有效、一次性（§3.11.5）';

-- 4) 我的视图：常用筛选可保存，随角色共享（§3.12.2）。
CREATE TABLE IF NOT EXISTS `saved_view` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户；平台账号为 0',
  `view_no` VARCHAR(32) NOT NULL COMMENT '视图编号',
  `biz_type` VARCHAR(32) NOT NULL COMMENT '业务列表：ACCOUNT/EXPORT/TRADE...',
  `view_name` VARCHAR(64) NOT NULL COMMENT '视图名称',
  `filters_json` JSON NOT NULL COMMENT '筛选条件快照（不含裸 SQL）',
  `role_code` VARCHAR(64) NULL DEFAULT NULL COMMENT '共享角色；空=仅创建人',
  `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '软删除标记（视图可隐藏，不物理删）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`view_no`),
  KEY `idx_1` (`tenant_id`,`biz_type`,`role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='我的视图：常用筛选可保存并随角色共享（§3.12.2）';

-- 5) 告警静默：有时限、有审批人，过期自动恢复（§15.5）。
CREATE TABLE IF NOT EXISTS `alert_silence` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `tenant_id` VARCHAR(32) NOT NULL DEFAULT '0' COMMENT '租户；平台为 0',
  `silence_no` VARCHAR(32) NOT NULL COMMENT '静默单号',
  `rule_code` VARCHAR(64) NOT NULL COMMENT '告警规则编码',
  `reason` VARCHAR(256) NOT NULL COMMENT '静默原因',
  `approver` VARCHAR(64) NOT NULL COMMENT '审批人（无审批人不得静默）',
  `start_at` DATETIME(3) NOT NULL COMMENT '开始时间',
  `end_at` DATETIME(3) NOT NULL COMMENT '结束时间（到期自动恢复）',
  `status` VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / EXPIRED / REVOKED',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`silence_no`),
  KEY `idx_1` (`rule_code`,`start_at`,`end_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='告警静默：有时限、有审批人，过期自动恢复（§15.5）';

-- 6) 新增权限码：租户自建角色写操作 + 我的视图。平台 ADMIN 授予。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('gov.role.create','租户自建角色创建','gov','role','create','P-OP-11','/v1/admin/govern/roles/create','L2','PUBLISHED',NOW(3),'v21'),
  ('gov.role.edit','租户自建角色编辑','gov','role','edit','P-OP-11','/v1/admin/govern/roles/update','L2','PUBLISHED',NOW(3),'v21'),
  ('gov.role.disable','租户自建角色停用','gov','role','disable','P-OP-11','/v1/admin/govern/roles/disable','L2','PUBLISHED',NOW(3),'v21'),
  ('gov.role.version','租户自建角色版本查询','gov','role','version','P-OP-11','/v1/admin/govern/roles/versions','L1','PUBLISHED',NOW(3),'v21'),
  ('gov.view.read','我的视图查询','gov','view','read','P-OP-11','/v1/admin/govern/saved-views','L1','PUBLISHED',NOW(3),'v21'),
  ('gov.view.write','我的视图保存/删除','gov','view','write','P-OP-11','/v1/admin/govern/saved-views/save','L1','PUBLISHED',NOW(3),'v21')
ON DUPLICATE KEY UPDATE `perm_name` = VALUES(`perm_name`);

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v21', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('gov.role.create','gov.role.edit','gov.role.disable','gov.role.version',
                     'gov.view.read','gov.view.write')
WHERE r.role_code = 'ADMIN' AND r.tenant_id = '0';

-- 回滚（人工执行，不在迁移内自动执行）：
--   DROP TABLE IF EXISTS alert_silence, saved_view, password_reset_token, role_version;
--   ALTER TABLE sys_user DROP COLUMN real_name;
--   DELETE FROM role_permission WHERE perm_code LIKE 'gov.role.%' OR perm_code LIKE 'gov.view.%';
--   DELETE FROM permission_code WHERE perm_code LIKE 'gov.role.%' OR perm_code LIKE 'gov.view.%';
