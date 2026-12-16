-- V28：组织架构（部门 / 岗位 / 人员归属与分配）+ 菜单类型扩展。
-- 依据：产品业务功能需求 §3.9（权限模型）、§3.11（账号体系）、§5.6.3（子账号/角色/数据域）、
--       §15.3（配置中心）、§18.1（四端页面结构）、§18.2（交互硬规则）。
-- 边界：只新增本文件；不修改历史迁移。所有表带 tenant_id / version / 审计列，禁止物理删除。
-- 幂等：建表用 IF NOT EXISTS；加列用 information_schema 检查后动态执行；种子用 ON DUPLICATE / INSERT IGNORE。

-- 1) 部门树。tenant_id=0 是平台默认组织；租户可建本租户组织。
CREATE TABLE IF NOT EXISTS `sys_dept` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
  `tenant_id` VARCHAR(32) NOT NULL DEFAULT '0' COMMENT '租户；0=平台',
  `parent_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '父部门；空=根',
  `name` VARCHAR(64) NOT NULL COMMENT '部门名称（租户内唯一）',
  `leader` VARCHAR(64) NULL DEFAULT NULL COMMENT '负责人',
  `sort_no` INT NOT NULL DEFAULT 0 COMMENT '排序（升序）',
  `status` VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / DISABLED',
  `deleted` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0=未删除；删除时写入自身 id（不物理删除）',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`name`,`deleted`),
  KEY `idx_1` (`tenant_id`,`parent_id`,`sort_no`),
  KEY `idx_2` (`tenant_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='部门树：租户内名称唯一，逻辑删除';

-- 2) 岗位。岗位是职责标签，不直接持有权限；权限仍由角色承载。
CREATE TABLE IF NOT EXISTS `sys_post` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
  `tenant_id` VARCHAR(32) NOT NULL DEFAULT '0' COMMENT '租户；0=平台',
  `post_code` VARCHAR(64) NOT NULL COMMENT '岗位编码（租户内唯一，创建后不可改）',
  `post_name` VARCHAR(64) NOT NULL COMMENT '岗位名称',
  `sort_no` INT NOT NULL DEFAULT 0 COMMENT '排序（升序）',
  `status` VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / DISABLED',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`post_code`),
  KEY `idx_1` (`tenant_id`,`status`,`sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='岗位定义：租户内编码唯一，不物理删除';

-- 3) 账号-岗位关联表（一个账号可兼多岗；不把数组塞进 sys_user）。
CREATE TABLE IF NOT EXISTS `sys_user_post` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `user_no` VARCHAR(32) NOT NULL COMMENT '账号（sys_user.user_no）',
  `post_id` BIGINT UNSIGNED NOT NULL COMMENT '岗位',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '授权人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`user_no`,`post_id`),
  KEY `idx_1` (`tenant_id`,`post_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账号-岗位关联：唯一键首列 tenant_id';

-- 4) sys_user 增部门归属与数据域。数据域只存本表，令牌里的范围由登录/刷新时装载。
--    六档：PLATFORM / SERVICE_PROVIDER / MERCHANT / DIRECT_MERCHANT / SELF / DEPT。
SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `sys_user` ADD COLUMN `dept_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT ''所属部门（sys_dept.id）'' AFTER `owner_no`',
  'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'dept_id');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `sys_user` ADD COLUMN `data_scope` VARCHAR(24) NOT NULL DEFAULT ''PLATFORM'' COMMENT ''数据域：PLATFORM/SERVICE_PROVIDER/MERCHANT/DIRECT_MERCHANT/SELF/DEPT'' AFTER `dept_id`',
  'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'data_scope');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 5) sys_menu 增菜单类型与前端组件配置（已有列复用，不重复加）。
--    DIR=目录 / MENU=菜单 / BUTTON=按钮；BUTTON 必须带 permission_code。
SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `sys_menu` ADD COLUMN `menu_type` VARCHAR(16) NOT NULL DEFAULT ''MENU'' COMMENT ''DIR/MENU/BUTTON'' AFTER `parent_code`',
  'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_menu' AND COLUMN_NAME = 'menu_type');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `sys_menu` ADD COLUMN `component` VARCHAR(128) NULL DEFAULT NULL COMMENT ''前端组件路径'' AFTER `path`',
  'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_menu' AND COLUMN_NAME = 'component');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `sys_menu` ADD COLUMN `keep_alive` TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''是否缓存页面'' AFTER `visible`',
  'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_menu' AND COLUMN_NAME = 'keep_alive');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `sys_menu` ADD COLUMN `external_link` VARCHAR(512) NULL DEFAULT NULL COMMENT ''外链地址；非空时点击跳外部'' AFTER `keep_alive`',
  'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_menu' AND COLUMN_NAME = 'external_link');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 5.1) 存量结构分组回填为目录：无路径、无权限码的一级节点是容器，不是可路由菜单。
UPDATE `sys_menu`
SET `menu_type` = 'DIR', `updated_by` = 'v28'
WHERE `tenant_id` = '0' AND `menu_type` = 'MENU' AND `parent_code` IS NULL
  AND (`path` IS NULL OR `path` = '') AND `permission_code` IS NULL;

-- 6) 平台默认组织种子（tenant_id=0）。名称/编码唯一，重复执行只更新展示字段。
INSERT INTO `sys_dept` (`tenant_id`, `parent_id`, `name`, `leader`, `sort_no`, `status`, `created_by`, `updated_by`)
VALUES ('0', NULL, '平台总部', '平台负责人', 10, 'ACTIVE', 'v28', 'v28')
ON DUPLICATE KEY UPDATE `leader` = VALUES(`leader`), `sort_no` = VALUES(`sort_no`);

INSERT INTO `sys_dept` (`tenant_id`, `parent_id`, `name`, `leader`, `sort_no`, `status`, `created_by`, `updated_by`)
SELECT '0', p.id, d.name, d.leader, d.sort_no, 'ACTIVE', 'v28', 'v28'
FROM `sys_dept` p
JOIN (
  SELECT '运营中心' AS name, '运营负责人' AS leader, 10 AS sort_no
  UNION ALL SELECT '技术中心', '技术负责人', 20
  UNION ALL SELECT '财务中心', '财务负责人', 30
  UNION ALL SELECT '风控合规中心', '风控负责人', 40
  UNION ALL SELECT '客户服务中心', '客服负责人', 50
) d
WHERE p.tenant_id = '0' AND p.name = '平台总部' AND p.deleted = 0
ON DUPLICATE KEY UPDATE `parent_id` = VALUES(`parent_id`), `leader` = VALUES(`leader`),
  `sort_no` = VALUES(`sort_no`), `updated_by` = VALUES(`updated_by`);

INSERT INTO `sys_post` (`tenant_id`, `post_code`, `post_name`, `sort_no`, `status`, `created_by`, `updated_by`)
VALUES
  ('0', 'PLATFORM_ADMIN', '平台管理员', 10, 'ACTIVE', 'v28', 'v28'),
  ('0', 'OP', '运营', 20, 'ACTIVE', 'v28', 'v28'),
  ('0', 'FINANCE', '财务', 30, 'ACTIVE', 'v28', 'v28'),
  ('0', 'RISK', '风控', 40, 'ACTIVE', 'v28', 'v28'),
  ('0', 'AUDIT', '审计', 50, 'ACTIVE', 'v28', 'v28'),
  ('0', 'SUPPORT', '客服', 60, 'ACTIVE', 'v28', 'v28')
ON DUPLICATE KEY UPDATE `post_name` = VALUES(`post_name`), `sort_no` = VALUES(`sort_no`),
  `updated_by` = VALUES(`updated_by`);

-- 7) 新增权限码：组织/人员/菜单（与既有 gov.menu.* 独立命名，避免重复码）。
--    一码一接口：每个操作独立一码，后端 @RequirePermission 与快照门禁一致。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('sys.dept.read','部门树查询','sys','dept','read','P-OP-11','/v1/admin/org/depts/tree','L1','PUBLISHED',NOW(3),'v28'),
  ('sys.dept.create','部门新建','sys','dept','create','P-OP-11','/v1/admin/org/depts/create','L2','PUBLISHED',NOW(3),'v28'),
  ('sys.dept.edit','部门编辑','sys','dept','edit','P-OP-11','/v1/admin/org/depts/update','L2','PUBLISHED',NOW(3),'v28'),
  ('sys.dept.status','部门启停','sys','dept','status','P-OP-11','/v1/admin/org/depts/status','L2','PUBLISHED',NOW(3),'v28'),
  ('sys.dept.delete','部门删除（逻辑删除）','sys','dept','delete','P-OP-11','/v1/admin/org/depts/delete','L2','PUBLISHED',NOW(3),'v28'),

  ('sys.post.read','岗位列表查询','sys','post','read','P-OP-11','/v1/admin/org/posts','L1','PUBLISHED',NOW(3),'v28'),
  ('sys.post.create','岗位新建','sys','post','create','P-OP-11','/v1/admin/org/posts/create','L2','PUBLISHED',NOW(3),'v28'),
  ('sys.post.edit','岗位编辑','sys','post','edit','P-OP-11','/v1/admin/org/posts/update','L2','PUBLISHED',NOW(3),'v28'),
  ('sys.post.status','岗位启停','sys','post','status','P-OP-11','/v1/admin/org/posts/status','L2','PUBLISHED',NOW(3),'v28'),

  ('sys.user.read','人员列表查询','sys','user','read','P-OP-11','/v1/admin/org/users','L1','PUBLISHED',NOW(3),'v28'),
  ('sys.user.create','人员新建（账号+部门+岗位+角色）','sys','user','create','P-OP-11','/v1/admin/org/users/create','L2','PUBLISHED',NOW(3),'v28'),
  ('sys.user.edit','人员编辑','sys','user','edit','P-OP-11','/v1/admin/org/users/update','L2','PUBLISHED',NOW(3),'v28'),
  ('sys.user.status','人员启停（支持批量）','sys','user','status','P-OP-11','/v1/admin/org/users/status','L2','PUBLISHED',NOW(3),'v28'),
  ('sys.user.resetpwd','人员重置密码','sys','user','resetpwd','P-OP-11','/v1/admin/org/users/reset-password','L2','PUBLISHED',NOW(3),'v28'),
  ('sys.user.assignrole','人员分配角色','sys','user','assignrole','P-OP-11','/v1/admin/org/users/roles','L2','PUBLISHED',NOW(3),'v28'),
  ('sys.user.assignpost','人员分配岗位','sys','user','assignpost','P-OP-11','/v1/admin/org/users/posts','L2','PUBLISHED',NOW(3),'v28'),
  ('sys.user.datascope','人员数据域设置','sys','user','datascope','P-OP-11','/v1/admin/org/users/data-scope','L2','PUBLISHED',NOW(3),'v28'),

  ('sys.menu.read','菜单树查询（类型/组件）','sys','menu','read','P-OP-11','/v1/admin/govern/menus','L1','PUBLISHED',NOW(3),'v28'),
  ('sys.menu.roleread','角色已授权菜单读取','sys','menu','roleread','P-OP-11','/v1/admin/govern/roles/{roleCode}/menus','L1','PUBLISHED',NOW(3),'v28'),
  ('sys.menu.create','菜单新建（目录/菜单/按钮）','sys','menu','create','P-OP-11','/v1/admin/govern/menus','L2','PUBLISHED',NOW(3),'v28'),
  ('sys.menu.edit','菜单编辑','sys','menu','edit','P-OP-11','/v1/admin/govern/menus/edit','L2','PUBLISHED',NOW(3),'v28'),
  ('sys.menu.status','菜单启停','sys','menu','status','P-OP-11','/v1/admin/govern/menus/status','L2','PUBLISHED',NOW(3),'v28'),
  ('sys.menu.sort','菜单排序','sys','menu','sort','P-OP-11','/v1/admin/govern/menus/sort','L2','PUBLISHED',NOW(3),'v28'),
  ('sys.menu.grant','角色-菜单/按钮授权','sys','menu','grant','P-OP-11','/v1/admin/govern/roles/{roleCode}/menus','L2','PUBLISHED',NOW(3),'v28'),
  ('sys.role.datascoperead','角色数据范围查询','sys','role','datascoperead','P-OP-11','/v1/admin/govern/roles/data-scope','L1','PUBLISHED',NOW(3),'v28'),
  ('sys.role.datascope','角色数据范围设置','sys','role','datascope','P-OP-11','/v1/admin/govern/roles/data-scope','L2','PUBLISHED',NOW(3),'v28')
ON DUPLICATE KEY UPDATE `perm_name` = VALUES(`perm_name`), `api_ref` = VALUES(`api_ref`),
  `risk_level` = VALUES(`risk_level`), `status` = VALUES(`status`);

-- 平台超管获得新权限码（历史租户角色需由平台运营按需授予，不自动放大）。
INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v28', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code LIKE 'sys.%'
WHERE r.role_code = 'ADMIN' AND r.tenant_id = '0';

-- 8) 平台菜单：治理中心新增「部门 / 岗位 / 人员」入口。
INSERT INTO `sys_menu`
  (`tenant_id`, `menu_code`, `parent_code`, `menu_type`, `title`, `path`, `component`, `icon`,
   `sort_no`, `end`, `permission_code`, `visible`, `keep_alive`, `external_link`, `status`,
   `builtin`, `created_by`, `updated_by`)
VALUES
  ('0','op.govern.depts','op.govern','MENU','部门管理','/admin/govern',NULL,NULL,35,'op',
   'sys.dept.read',1,0,NULL,'ACTIVE',1,'v28','v28'),
  ('0','op.govern.posts','op.govern','MENU','岗位管理','/admin/govern',NULL,NULL,36,'op',
   'sys.post.read',1,0,NULL,'ACTIVE',1,'v28','v28'),
  ('0','op.govern.users','op.govern','MENU','人员管理','/admin/govern',NULL,NULL,37,'op',
   'sys.user.read',1,0,NULL,'ACTIVE',1,'v28','v28')
ON DUPLICATE KEY UPDATE `parent_code` = VALUES(`parent_code`), `title` = VALUES(`title`),
  `path` = VALUES(`path`), `sort_no` = VALUES(`sort_no`), `permission_code` = VALUES(`permission_code`),
  `visible` = VALUES(`visible`), `updated_by` = VALUES(`updated_by`);

-- 存量授权回填：只补角色已持有权限码的新菜单，保持"有权限就能看到入口"。
INSERT IGNORE INTO `role_menu` (`tenant_id`, `role_id`, `menu_code`, `granted_by`, `granted_at`)
SELECT DISTINCT r.tenant_id, r.id, m.menu_code, 'v28', NOW(3)
FROM `role` r
JOIN `sys_menu` m ON m.tenant_id = '0' AND m.status = 'ACTIVE' AND m.visible = 1
JOIN `role_permission` rp ON rp.tenant_id = r.tenant_id AND rp.role_id = r.id
 AND rp.perm_code = m.permission_code
WHERE m.menu_code IN ('op.govern.depts','op.govern.posts','op.govern.users');

-- 回滚（人工执行，不在迁移内自动执行）：
--   DROP TABLE IF EXISTS sys_user_post, sys_post, sys_dept;
--   ALTER TABLE sys_user DROP COLUMN data_scope, DROP COLUMN dept_id;
--   ALTER TABLE sys_menu DROP COLUMN external_link, DROP COLUMN keep_alive,
--     DROP COLUMN component, DROP COLUMN menu_type;
--   DELETE FROM role_menu WHERE menu_code IN ('op.govern.depts','op.govern.posts','op.govern.users');
--   DELETE FROM sys_menu WHERE menu_code IN ('op.govern.depts','op.govern.posts','op.govern.users');
--   DELETE FROM role_permission WHERE perm_code LIKE 'sys.%';
--   DELETE FROM permission_code WHERE perm_code LIKE 'sys.%';
