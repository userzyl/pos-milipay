-- V23：P2-14 B2（OP 其余 11 页 + 导出）一码一 operation。
-- 仅授予平台 ADMIN；页面引用按 01/08，02/06 正式注册留档到文档批。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('route.rule.detail','路由规则详情','route','rule','detail','P-OP-05','/v1/admin/route/rules/detail','L1','PUBLISHED',NOW(3),'v23'),
  ('route.rule.options','路由规则下拉','route','rule','options','P-OP-05','/v1/admin/route/rules/options','L1','PUBLISHED',NOW(3),'v23'),
  ('route.rule.status','路由规则上下线','route','rule','status','P-OP-05','/v1/admin/route/rules/status','L2','PUBLISHED',NOW(3),'v23'),
  ('trade.order.page','交易分页查询','trade','order','page','P-OP-06','/v1/admin/trade/orders','L1','PUBLISHED',NOW(3),'v23'),
  ('trade.order.detail','交易详情','trade','order','detail','P-OP-06','/v1/admin/trade/orders/detail','L1','PUBLISHED',NOW(3),'v23'),
  ('trade.order.close','平台关单','trade','order','close','P-OP-06','/v1/admin/trade/orders/close','L3','PUBLISHED',NOW(3),'v23'),
  ('trade.abnormal.read','异常池查询','trade','abnormal','read','P-OP-06','/v1/admin/trade/abnormals','L1','PUBLISHED',NOW(3),'v23'),
  ('trade.order.export','交易导出','trade','order','export','P-OP-06','/v1/admin/trade/orders/export','L2','PUBLISHED',NOW(3),'v23'),
  ('finance.settlement.detail','结算单详情','finance','settlement','detail','P-OP-07','/v1/admin/settle/orders/detail','L1','PUBLISHED',NOW(3),'v23'),
  ('finance.settlement.export','结算单导出','finance','settlement','export','P-OP-07','/v1/admin/settle/orders/export','L2','PUBLISHED',NOW(3),'v23'),
  ('risk.rule.detail','风控规则详情','risk','rule','detail','P-OP-08','/v1/admin/risk/rules/detail','L1','PUBLISHED',NOW(3),'v23'),
  ('risk.rule.options','风控规则下拉','risk','rule','options','P-OP-08','/v1/admin/risk/rules/options','L1','PUBLISHED',NOW(3),'v23'),
  ('open.app.read','开放应用分页','open','app','read','P-OP-09','/v1/admin/open/apps','L1','PUBLISHED',NOW(3),'v23'),
  ('open.app.detail','开放应用详情','open','app','detail','P-OP-09','/v1/admin/open/apps/detail','L1','PUBLISHED',NOW(3),'v23'),
  ('open.app.options','开放应用下拉','open','app','options','P-OP-09','/v1/admin/open/apps/options','L1','PUBLISHED',NOW(3),'v23'),
  ('open.app.status','开放应用启停','open','app','status','P-OP-09','/v1/admin/open/apps/status','L2','PUBLISHED',NOW(3),'v23'),
  ('saas.plan.detail','套餐详情','saas','plan','detail','P-OP-10','/v1/admin/govern/plans/detail','L1','PUBLISHED',NOW(3),'v23'),
  ('saas.plan.write','套餐配置','saas','plan','write','P-OP-10','/v1/admin/govern/plans','L2','PUBLISHED',NOW(3),'v23'),
  ('gov.account.read','治理账号查询','gov','account','read','P-OP-11','/v1/admin/govern/accounts','L1','PUBLISHED',NOW(3),'v23'),
  ('gov.role.read','治理角色查询','gov','role','read','P-OP-11','/v1/admin/govern/roles','L1','PUBLISHED',NOW(3),'v23'),
  ('finance.profit.detail','分润单详情','finance','profit','detail','P-OP-13','/v1/admin/settle/profits/detail','L1','PUBLISHED',NOW(3),'v23'),
  ('saas.tenant.page','租户分页','saas','tenant','page','P-OP-14','/v1/admin/govern/tenants','L1','PUBLISHED',NOW(3),'v23'),
  ('saas.tenant.detail','租户详情','saas','tenant','detail','P-OP-14','/v1/admin/govern/tenants/detail','L1','PUBLISHED',NOW(3),'v23'),
  ('saas.tenant.status','租户状态迁移','saas','tenant','status','P-OP-14','/v1/admin/govern/tenants/status','L3','PUBLISHED',NOW(3),'v23'),
  ('saas.tenant.export','租户导出','saas','tenant','export','P-OP-14','/v1/admin/govern/tenants/export','L2','PUBLISHED',NOW(3),'v23'),
  ('saas.bill.page','SaaS 账单分页','saas','bill','page','P-OP-15','/v1/admin/govern/saas/bills','L1','PUBLISHED',NOW(3),'v23'),
  ('saas.bill.detail','SaaS 账单详情','saas','bill','detail','P-OP-15','/v1/admin/govern/saas/bills/detail','L1','PUBLISHED',NOW(3),'v23'),
  ('saas.bill.export','SaaS 账单导出','saas','bill','export','P-OP-15','/v1/admin/govern/saas/bills/export','L2','PUBLISHED',NOW(3),'v23'),
  ('saas.renewal.page','续约分页','saas','renewal','page','P-OP-16','/v1/admin/govern/saas/renewals','L1','PUBLISHED',NOW(3),'v23'),
  ('saas.renewal.detail','续约详情','saas','renewal','detail','P-OP-16','/v1/admin/govern/saas/renewals/detail','L1','PUBLISHED',NOW(3),'v23'),
  ('saas.renewal.export','续约导出','saas','renewal','export','P-OP-16','/v1/admin/govern/saas/renewals/export','L2','PUBLISHED',NOW(3),'v23'),
  ('export.task.read','导出任务状态','export','task','read','P-OP-07','/v1/admin/export/{exportNo}','L1','PUBLISHED',NOW(3),'v23'),
  ('export.task.download','导出文件下载','export','task','download','P-OP-07','/v1/admin/export/{exportNo}/download','L2','PUBLISHED',NOW(3),'v23')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v23', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN (
    'route.rule.detail','route.rule.options','route.rule.status',
    'trade.order.page','trade.order.detail','trade.order.close','trade.abnormal.read',
    'trade.order.export','finance.settlement.detail','finance.settlement.export',
    'risk.rule.detail','risk.rule.options','open.app.read','open.app.detail','open.app.options',
    'open.app.status','saas.plan.detail','saas.plan.write','gov.account.read','gov.role.read',
    'finance.profit.detail','saas.tenant.page','saas.tenant.detail','saas.tenant.status',
    'saas.tenant.export','saas.bill.page','saas.bill.detail','saas.bill.export',
    'saas.renewal.page','saas.renewal.detail','saas.renewal.export',
    'export.task.read','export.task.download')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
