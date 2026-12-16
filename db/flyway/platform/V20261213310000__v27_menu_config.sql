-- V27：菜单定义 + 角色-菜单授权（§3.9 权限模型 / §3.11.4 权限分配 / §5.6.3 子账号 / §15.3 配置中心 / §18.1 页面结构 / §18.2 交互硬规则）。
-- 只做新增，不修改历史迁移；回滚见文件末注释（人工执行）。
-- 平台模板统一 tenant_id='0'：仅平台可见/可改；租户授权落在 role_menu.tenant_id。

-- 1) 菜单定义：menu_code 创建后不可改；不可物理删除，只能停用（status）。
CREATE TABLE IF NOT EXISTS `sys_menu` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
  `tenant_id` VARCHAR(32) NOT NULL DEFAULT '0' COMMENT '租户；0=平台模板',
  `menu_code` VARCHAR(64) NOT NULL COMMENT '菜单编码（创建后不可改）',
  `parent_code` VARCHAR(64) NULL DEFAULT NULL COMMENT '父菜单编码；空=一级菜单',
  `title` VARCHAR(64) NOT NULL COMMENT '菜单标题',
  `path` VARCHAR(128) NULL DEFAULT NULL COMMENT '前端路由路径',
  `icon` VARCHAR(64) NULL DEFAULT NULL COMMENT '图标标识',
  `sort_no` INT NOT NULL DEFAULT 0 COMMENT '排序值（升序）',
  `end` VARCHAR(8) NOT NULL DEFAULT 'op' COMMENT '端：op/sp/mch/dm/cs',
  `permission_code` VARCHAR(64) NULL DEFAULT NULL COMMENT '可见所需权限码；空=结构分组',
  `visible` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否展示（1=展示）',
  `status` VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE/DISABLED',
  `builtin` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否内置种子',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`menu_code`),
  KEY `idx_1` (`tenant_id`,`end`,`parent_code`,`sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='菜单定义：平台模板 tenant_id=0，创建后不可改码、不可物理删除';

-- 2) 角色-菜单授权：唯一键首列 tenant_id；只记录授权关系，不复制菜单内容。
CREATE TABLE IF NOT EXISTS `role_menu` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `role_id` BIGINT UNSIGNED NOT NULL COMMENT '角色',
  `menu_code` VARCHAR(64) NOT NULL COMMENT '菜单编码',
  `granted_by` VARCHAR(64) NOT NULL COMMENT '授权人',
  `granted_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '授权时间 UTC',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间 UTC',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`role_id`,`menu_code`),
  KEY `idx_1` (`tenant_id`,`menu_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色-菜单授权（§3.11.4）';

-- 3) 菜单种子：平台模板。四端一级菜单 + 治理二级；permission_code 对齐 PermissionCodes。
INSERT INTO `sys_menu`
  (`tenant_id`, `menu_code`, `parent_code`, `title`, `path`, `icon`, `sort_no`, `end`,
   `permission_code`, `visible`, `status`, `builtin`, `created_by`, `updated_by`)
VALUES
  -- 平台运营端
  ('0','op.workbench',NULL,'工作台','/admin/',NULL,10,'op',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','op.channel',NULL,'渠道与号源',NULL,NULL,20,'op',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','op.channel.channels','op.channel','渠道列表','/admin/channel/channels',NULL,10,'op','channel.channel.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.channel.sources','op.channel','号源列表','/admin/channel/sources',NULL,20,'op','channel.source.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.channel.allocation','op.channel','号源分配','/admin/channel/allocation',NULL,30,'op','channel.source.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.channel.edit','op.channel','渠道管理','/admin/channel/edit',NULL,40,'op','channel.channel.create',1,'ACTIVE',1,'v27','v27'),
  ('0','op.channel.source-edit','op.channel','号源管理','/admin/channel/source-edit',NULL,50,'op','channel.source.create',1,'ACTIVE',1,'v27','v27'),
  ('0','op.channel.mappings','op.channel','进件映射台账','/admin/channel/mappings',NULL,60,'op','merchant.applyment.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.channel.credentials','op.channel','凭证台账','/admin/channel/credentials',NULL,70,'op','channel.credential.list',1,'ACTIVE',1,'v27','v27'),
  ('0','op.channel.integration','op.channel','联调清单','/admin/channel/integration',NULL,80,'op','channel.param.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.merchant',NULL,'服务商与商户',NULL,NULL,30,'op',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','op.merchant.sp','op.merchant','服务商管理','/admin/sp',NULL,10,'op','sp.profile.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.merchant.mch','op.merchant','商户管理','/admin/mch',NULL,20,'op','merchant.profile.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.merchant.dm','op.merchant','直连商户','/admin/dm',NULL,30,'op','merchant.direct.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.merchant.rates','op.merchant','费率与分润','/admin/finance/rates',NULL,40,'op','rate.version.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.merchant.qualifications','op.merchant','商户资质','/admin/mch/qualifications',NULL,50,'op','merchant.kyc.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.merchant.deactivate','op.merchant','停用作业链','/admin/mch/deactivate',NULL,60,'op','merchant.deactivate.list',1,'ACTIVE',1,'v27','v27'),
  ('0','op.trade',NULL,'交易与财务',NULL,NULL,40,'op',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','op.trade.orders','op.trade','交易流水','/admin/trade/orders',NULL,10,'op','trade.order.page',1,'ACTIVE',1,'v27','v27'),
  ('0','op.trade.settlements','op.trade','结算单','/admin/finance/settlements',NULL,20,'op','finance.settlement.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.trade.payouts','op.trade','划付与账户','/admin/finance/payouts',NULL,30,'op','finance.payout.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.trade.recon','op.trade','对账与差异','/admin/finance/recon',NULL,40,'op','finance.recon.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.trade.invoices','op.trade','发票','/admin/finance/invoices',NULL,50,'op','finance.invoice.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.trade.adjustments','op.trade','调账与冲正','/admin/finance/adjustments',NULL,60,'op','finance.adjust.create',1,'ACTIVE',1,'v27','v27'),
  ('0','op.trade.splits','op.trade','分账','/admin/finance/splits',NULL,70,'op','finance.split.create',1,'ACTIVE',1,'v27','v27'),
  ('0','op.trade.deposits','op.trade','保证金','/admin/finance/deposits',NULL,80,'op','finance.guarantee.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.trade.profit','op.trade','服务商分润','/admin/sp/finance',NULL,90,'op','finance.profit.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.route-risk',NULL,'路由与风控',NULL,NULL,50,'op',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','op.route-risk.route','op.route-risk','路由规则','/admin/route/rules',NULL,10,'op','route.rule.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.route-risk.risk','op.route-risk','风控与合规','/admin/risk/rules',NULL,20,'op','risk.rule.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.saas',NULL,'开放与商业化',NULL,NULL,60,'op',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','op.saas.open','op.saas','开放应用','/admin/open/apps',NULL,10,'op','open.app.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.saas.plans','op.saas','套餐档位','/admin/saas/plans',NULL,20,'op','saas.plan.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.saas.tenants','op.saas','租户生命周期','/admin/saas/tenants',NULL,30,'op','saas.tenant.page',1,'ACTIVE',1,'v27','v27'),
  ('0','op.saas.bills','op.saas','月度账单','/admin/saas/bills',NULL,40,'op','saas.bill.page',1,'ACTIVE',1,'v27','v27'),
  ('0','op.saas.renewals','op.saas','续约推进','/admin/saas/renewals',NULL,50,'op','saas.renewal.page',1,'ACTIVE',1,'v27','v27'),
  ('0','op.govern',NULL,'平台治理',NULL,NULL,70,'op',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','op.govern.accounts','op.govern','账号','/admin/govern',NULL,10,'op','gov.account.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.govern.roles','op.govern','角色与权限','/admin/govern',NULL,20,'op','gov.role.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.govern.menus','op.govern','菜单配置','/admin/govern',NULL,30,'op','gov.menu.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.govern.approvals','op.govern','审批','/admin/govern',NULL,40,'op','gov.approval.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.govern.actas','op.govern','代操作','/admin/govern',NULL,50,'op','gov.actas.apply',1,'ACTIVE',1,'v27','v27'),
  ('0','op.govern.configs','op.govern','配置与公告','/admin/govern',NULL,60,'op','gov.config.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.govern.alerts','op.govern','告警与工单','/admin/govern',NULL,70,'op','gov.alert.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.govern.jobs','op.govern','任务与通知','/admin/govern',NULL,80,'op','job.definition.read',1,'ACTIVE',1,'v27','v27'),
  ('0','op.govern.logs','op.govern','日志中心','/admin/govern/logs',NULL,90,'op','gov.audit.log.search',1,'ACTIVE',1,'v27','v27'),
  ('0','op.govern.exports','op.govern','导出中心','/admin/govern/exports',NULL,100,'op','export.task.read',1,'ACTIVE',1,'v27','v27'),

  -- 服务商端
  ('0','sp.workbench',NULL,'工作台','/partner/home',NULL,10,'sp','sp.home.read',1,'ACTIVE',1,'v27','v27'),
  ('0','sp.merchant',NULL,'商户与号源',NULL,NULL,20,'sp',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','sp.merchant.list','sp.merchant','名下商户','/partner/merchants',NULL,10,'sp','sp.merchant.read',1,'ACTIVE',1,'v27','v27'),
  ('0','sp.merchant.sources','sp.merchant','我的号源','/partner/sources',NULL,20,'sp','sp.source.read',1,'ACTIVE',1,'v27','v27'),
  ('0','sp.merchant.route','sp.merchant','路由可见范围','/partner/route-view',NULL,30,'sp','sp.route.view',1,'ACTIVE',1,'v27','v27'),
  ('0','sp.merchant.qualifications','sp.merchant','资质台账','/partner/qualifications',NULL,40,'sp','sp.qualification.read',1,'ACTIVE',1,'v27','v27'),
  ('0','sp.finance',NULL,'财务与分润',NULL,NULL,30,'sp',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','sp.finance.profits','sp.finance','分润账单','/partner/profit',NULL,10,'sp','sp.profit.read',1,'ACTIVE',1,'v27','v27'),
  ('0','sp.finance.settlements','sp.finance','结算单','/partner/settlements',NULL,20,'sp','sp.settlement.read',1,'ACTIVE',1,'v27','v27'),
  ('0','sp.finance.invoices','sp.finance','发票','/partner/invoices',NULL,30,'sp','sp.invoice.read',1,'ACTIVE',1,'v27','v27'),
  ('0','sp.support',NULL,'支持与账号',NULL,NULL,40,'sp',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','sp.support.tickets','sp.support','工单','/partner/tickets',NULL,10,'sp','sp.ticket.read',1,'ACTIVE',1,'v27','v27'),
  ('0','sp.support.agents','sp.support','代理与推广员','/partner/agents',NULL,20,'sp','sp.agent.read',1,'ACTIVE',1,'v27','v27'),
  ('0','sp.support.staff','sp.support','子账号与角色','/partner/staff',NULL,30,'sp','sp.staff.read',1,'ACTIVE',1,'v27','v27'),
  ('0','sp.support.profile','sp.support','服务商资料','/partner/profile',NULL,40,'sp','sp.profile.self.read',1,'ACTIVE',1,'v27','v27'),

  -- 商户端
  ('0','mch.workbench',NULL,'工作台','/mch/home',NULL,10,'mch','mch.home.read',1,'ACTIVE',1,'v27','v27'),
  ('0','mch.trade',NULL,'交易与对账',NULL,NULL,20,'mch',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','mch.trade.orders','mch.trade','交易查询','/mch/trades',NULL,10,'mch','mch.trade.read',1,'ACTIVE',1,'v27','v27'),
  ('0','mch.trade.refunds','mch.trade','退款','/mch/refunds',NULL,20,'mch','mch.refund.read',1,'ACTIVE',1,'v27','v27'),
  ('0','mch.trade.recon','mch.trade','对账','/mch/recon',NULL,30,'mch','mch.recon.read',1,'ACTIVE',1,'v27','v27'),
  ('0','mch.finance',NULL,'财务',NULL,NULL,30,'mch',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','mch.finance.settlements','mch.finance','结算记录','/mch/settlements',NULL,10,'mch','mch.settlement.read',1,'ACTIVE',1,'v27','v27'),
  ('0','mch.finance.invoices','mch.finance','发票','/mch/invoices',NULL,20,'mch','mch.invoice.read',1,'ACTIVE',1,'v27','v27'),
  ('0','mch.profile',NULL,'门店与资料',NULL,NULL,40,'mch',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','mch.profile.stores','mch.profile','门店资料','/mch/stores',NULL,10,'mch','mch.store.read',1,'ACTIVE',1,'v27','v27'),
  ('0','mch.profile.terminals','mch.profile','终端状态','/mch/terminals',NULL,20,'mch','mch.terminal.read',1,'ACTIVE',1,'v27','v27'),
  ('0','mch.profile.apps','mch.profile','应用与对接','/mch/apps',NULL,30,'mch','mch.app.read',1,'ACTIVE',1,'v27','v27'),
  ('0','mch.profile.self','mch.profile','商户资料','/mch/profile',NULL,40,'mch','mch.profile.read',1,'ACTIVE',1,'v27','v27'),
  ('0','mch.support',NULL,'员工与帮助',NULL,NULL,50,'mch',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','mch.support.staff','mch.support','员工账号','/mch/staff',NULL,10,'mch','mch.staff.read',1,'ACTIVE',1,'v27','v27'),
  ('0','mch.support.help','mch.support','公告与帮助','/mch/help',NULL,20,'mch','mch.ticket.read',1,'ACTIVE',1,'v27','v27'),
  ('0','mch.support.risk','mch.support','风险处置','/mch/risk',NULL,30,'mch','mch.risk.read',1,'ACTIVE',1,'v27','v27'),

  -- 直连商户端
  ('0','dm.workbench',NULL,'工作台','/dm/home',NULL,10,'dm','dm.home.read',1,'ACTIVE',1,'v27','v27'),
  ('0','dm.trade',NULL,'交易与对账',NULL,NULL,20,'dm',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','dm.trade.orders','dm.trade','交易查询','/dm/trades',NULL,10,'dm','dm.trade.read',1,'ACTIVE',1,'v27','v27'),
  ('0','dm.trade.recon','dm.trade','对账与差异','/dm/recon',NULL,20,'dm','dm.settlement.read',1,'ACTIVE',1,'v27','v27'),
  ('0','dm.finance',NULL,'结算与应用',NULL,NULL,30,'dm',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','dm.finance.settlements','dm.finance','结算记录','/dm/settlements',NULL,10,'dm','dm.settlement.read',1,'ACTIVE',1,'v27','v27'),
  ('0','dm.finance.apps','dm.finance','应用与对接','/dm/apps',NULL,20,'dm','dm.app.read',1,'ACTIVE',1,'v27','v27'),
  ('0','dm.profile',NULL,'商户资料',NULL,NULL,40,'dm',NULL,1,'ACTIVE',1,'v27','v27'),
  ('0','dm.profile.self','dm.profile','商户资料','/dm/profile',NULL,10,'dm','dm.profile.read',1,'ACTIVE',1,'v27','v27'),
  ('0','dm.profile.settle','dm.profile','门店与独立结算','/dm/settle-config',NULL,20,'dm','dm.settlement.read',1,'ACTIVE',1,'v27','v27')
ON DUPLICATE KEY UPDATE
  `parent_code` = VALUES(`parent_code`),
  `title` = VALUES(`title`),
  `path` = VALUES(`path`),
  `sort_no` = VALUES(`sort_no`),
  `end` = VALUES(`end`),
  `permission_code` = VALUES(`permission_code`),
  `visible` = VALUES(`visible`),
  `builtin` = VALUES(`builtin`),
  `updated_by` = VALUES(`updated_by`);

-- 4) 新增权限码：菜单配置七码（一码一接口，页面 P-OP-11）。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('gov.menu.read','菜单树读取','gov','menu','read','P-OP-11','/v1/admin/govern/menus','L1','PUBLISHED',NOW(3),'v27'),
  ('gov.menu.role.read','角色已授权菜单读取','gov','menu','roleread','P-OP-11','/v1/admin/govern/roles/{roleCode}/menus','L1','PUBLISHED',NOW(3),'v27'),
  ('gov.menu.create','菜单新建','gov','menu','create','P-OP-11','/v1/admin/govern/menus','L2','PUBLISHED',NOW(3),'v27'),
  ('gov.menu.edit','菜单编辑','gov','menu','edit','P-OP-11','/v1/admin/govern/menus/edit','L2','PUBLISHED',NOW(3),'v27'),
  ('gov.menu.status','菜单启停','gov','menu','status','P-OP-11','/v1/admin/govern/menus/status','L2','PUBLISHED',NOW(3),'v27'),
  ('gov.menu.sort','菜单排序','gov','menu','sort','P-OP-11','/v1/admin/govern/menus/sort','L2','PUBLISHED',NOW(3),'v27'),
  ('gov.menu.grant','角色-菜单授权','gov','menu','grant','P-OP-11','/v1/admin/govern/roles/{roleCode}/menus','L2','PUBLISHED',NOW(3),'v27')
ON DUPLICATE KEY UPDATE `perm_name` = VALUES(`perm_name`);

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v27', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('gov.menu.read','gov.menu.role.read','gov.menu.create','gov.menu.edit',
                     'gov.menu.status','gov.menu.sort','gov.menu.grant')
WHERE r.role_code = 'ADMIN' AND r.tenant_id = '0';

-- 5) 存量授权回填：按角色现有权限集合授予对应端的菜单，保持"权限码可见即可见"的既有行为。
--    只补角色已持有权限的菜单；无权限码的结构分组一并授予，保证子菜单可达。
INSERT IGNORE INTO `role_menu` (`tenant_id`, `role_id`, `menu_code`, `granted_by`, `granted_at`)
SELECT DISTINCT r.tenant_id, r.id, m.menu_code, 'v27', NOW(3)
FROM `role` r
JOIN `sys_menu` m
  ON m.tenant_id = '0'
 AND m.status = 'ACTIVE'
 AND m.visible = 1
 AND m.end = CASE r.owner_type
               WHEN 'SP' THEN 'sp'
               WHEN 'MCH' THEN 'mch'
               WHEN 'DIRECT' THEN 'dm'
               ELSE 'op'
             END
WHERE m.permission_code IS NULL
   OR m.permission_code IN (
        SELECT rp.perm_code FROM `role_permission` rp
        WHERE rp.tenant_id = r.tenant_id AND rp.role_id = r.id
      );

-- 回滚（人工执行，不在迁移内自动执行）：
--   DROP TABLE IF EXISTS role_menu, sys_menu;
--   DELETE FROM role_permission WHERE perm_code LIKE 'gov.menu.%';
--   DELETE FROM permission_code WHERE perm_code LIKE 'gov.menu.%';
