-- V19：N-P2-6 权限码全量拆分（permission_granularity=split）
-- 一个权限码只对应一个 management operation；本迁移注册拆分新增码并授予 ADMIN。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('channel.channel.read','渠道列表查询','channel','channel','read','P-OP-01','/v1/admin/channel/list','L1','PUBLISHED',NOW(3),'v19'),
  ('channel.param.read','渠道参数查询','channel','param','read','P-OP-12','/v1/admin/source/param','L1','PUBLISHED',NOW(3),'v19'),
  ('channel.capacity.read','号源容量查询','channel','capacity','read','P-OP-12','/v1/admin/source/capacity','L1','PUBLISHED',NOW(3),'v19'),
  ('channel.statusmap.read','渠道状态映射查询','channel','statusmap','read','P-OP-01','/v1/admin/channel/status-map','L1','PUBLISHED',NOW(3),'v19'),
  ('channel.maintenance.read','维护窗口查询','channel','maintenance','read','P-OP-01','/v1/admin/channel/maintain-window','L1','PUBLISHED',NOW(3),'v19'),
  ('channel.scene.read','号源场景查询','channel','scene','read','P-OP-12','/v1/admin/source/scenes','L1','PUBLISHED',NOW(3),'v19'),
  ('channel.health.read','号源健康查询','channel','health','read','P-OP-12','/v1/admin/source/health','L1','PUBLISHED',NOW(3),'v19'),
  ('channel.appid.read','号源 AppID 查询','channel','appid','read','P-OP-12','/v1/admin/source/appids','L1','PUBLISHED',NOW(3),'v19'),
  ('channel.category.read','渠道类目查询','channel','category','read','P-OP-01','/v1/admin/channel/categories','L1','PUBLISHED',NOW(3),'v19'),
  ('channel.capability.read','渠道能力查询','channel','capability','read','P-OP-01','/v1/admin/channel/capabilities','L1','PUBLISHED',NOW(3),'v19'),
  ('channel.scene.write','号源场景维护','channel','scene','write','P-OP-12','/v1/admin/source/scene','L2','PUBLISHED',NOW(3),'v19'),
  ('channel.param.write','渠道参数维护','channel','param','write','P-OP-12','/v1/admin/source/param','L2','PUBLISHED',NOW(3),'v19'),
  ('channel.appid.write','号源 AppID 维护','channel','appid','write','P-OP-12','/v1/admin/source/appid','L2','PUBLISHED',NOW(3),'v19'),
  ('channel.category.write','渠道类目维护','channel','category','write','P-OP-01','/v1/admin/channel/category','L2','PUBLISHED',NOW(3),'v19'),
  ('channel.capacity.reserve','号源容量预占','channel','capacity','reserve','P-OP-12','/v1/admin/source/reserve','L2','PUBLISHED',NOW(3),'v19'),
  ('merchant.profile.detail','商户详情查看','merchant','profile','detail','P-OP-03','/v1/admin/mch/detail','L1','PUBLISHED',NOW(3),'v19'),
  ('merchant.applyment.read','进件列表查看','merchant','applyment','read','P-OP-03','/v1/admin/mch/applyments','L1','PUBLISHED',NOW(3),'v19'),
  ('merchant.entity.read','商户主体查看','merchant','entity','read','P-OP-03','/v1/admin/merchant/entity/{type}','L1','PUBLISHED',NOW(3),'v19'),
  ('merchant.entitytype.read','主体类型查看','merchant','entity_type','read','P-OP-03','/v1/admin/merchant/entity-types','L1','PUBLISHED',NOW(3),'v19'),
  ('saas.subscription.write','SaaS 订阅','saas','subscription','write','P-OP-14','/v1/admin/govern/saas/subscribe','L2','PUBLISHED',NOW(3),'v19'),
  ('saas.usage.write','SaaS 用量登记','saas','usage','write','P-OP-15','/v1/admin/govern/saas/usage','L2','PUBLISHED',NOW(3),'v19'),
  ('saas.bill.adjust','SaaS 账单争议调整','saas','bill','adjust','P-OP-15','/v1/admin/govern/saas/bill/dispute-adjust','L3','PUBLISHED',NOW(3),'v19'),
  ('saas.bill.paid','SaaS 账单收款','saas','bill','paid','P-OP-15','/v1/admin/govern/saas/bill/paid','L2','PUBLISHED',NOW(3),'v19'),
  ('saas.bill.void','SaaS 账单作废','saas','bill','void','P-OP-15','/v1/admin/govern/saas/bill/void','L3','PUBLISHED',NOW(3),'v19'),
  ('finance.recon.run','对账执行','finance','recon','run','P-OP-07','/v1/admin/recon/reconcile','L3','PUBLISHED',NOW(3),'v19'),
  ('finance.recon.nextround','对账追平轮次','finance','recon','next_round','P-OP-07','/v1/admin/recon/next-round','L3','PUBLISHED',NOW(3),'v19'),
  ('finance.recon.autoclose','对账自动终态','finance','recon','auto_close','P-OP-07','/v1/admin/recon/auto-close','L3','PUBLISHED',NOW(3),'v19'),
  ('finance.recon.fileparse','对账文件解析','finance','recon','file_parse','P-OP-07','/v1/admin/recon/files/parse','L3','PUBLISHED',NOW(3),'v19'),
  ('finance.recon.diffread','对账差异查询','finance','recon','diff.read','P-OP-07','/v1/admin/recon/diffs','L1','PUBLISHED',NOW(3),'v19'),
  ('finance.recon.fileread','对账文件查询','finance','recon','file.read','P-OP-07','/v1/admin/recon/files','L1','PUBLISHED',NOW(3),'v19'),
  ('route.rule.read','路由规则查询','route','rule','read','P-OP-05','/v1/admin/route/rules','L1','PUBLISHED',NOW(3),'v19'),
  ('route.weight.read','路由权重查询','route','weight','read','P-OP-05','/v1/admin/route/weights','L1','PUBLISHED',NOW(3),'v19'),
  ('route.degrade.read','路由降级查询','route','degrade','read','P-OP-05','/v1/admin/route/degrades','L1','PUBLISHED',NOW(3),'v19'),
  ('route.recover.write','路由恢复','route','recover','write','P-OP-05','/v1/admin/route/recover','L3','PUBLISHED',NOW(3),'v19'),
  ('finance.settlement.balanceread','结算余额查询','finance','settlement','balance.read','P-OP-07','/v1/admin/settle/balances','L1','PUBLISHED',NOW(3),'v19'),
  ('finance.settlement.flowread','结算流水查询','finance','settlement','flow.read','P-OP-07','/v1/admin/settle/flows','L1','PUBLISHED',NOW(3),'v19'),
  ('finance.settlement.voucherread','结算凭证查询','finance','settlement','voucher.read','P-OP-07','/v1/admin/settle/vouchers','L1','PUBLISHED',NOW(3),'v19'),
  ('finance.payout.create','划付创建','finance','payout','create','P-OP-07','/v1/admin/settle/payouts/create','L3','PUBLISHED',NOW(3),'v19'),
  ('finance.payout.paid','划付到账','finance','payout','paid','P-OP-07','/v1/admin/settle/payouts/paid','L3','PUBLISHED',NOW(3),'v19'),
  ('finance.payout.fail','划付失败回执','finance','payout','fail','P-OP-07','/v1/admin/settle/payouts/failed','L3','PUBLISHED',NOW(3),'v19'),
  ('finance.split.create','分账创建','finance','split','create','P-OP-07','/v1/admin/settle/split','L3','PUBLISHED',NOW(3),'v19'),
  ('finance.profit.bill','分润出账','finance','profit','bill','P-OP-13','/v1/admin/settle/profit/bill','L3','PUBLISHED',NOW(3),'v19'),
  ('risk.rule.rollback','风控规则回滚','risk','rule','rollback','P-OP-08','/v1/admin/risk/rule/rollback','L3','PUBLISHED',NOW(3),'v19'),
  ('risk.rule.disable','风控规则停用','risk','rule','disable','P-OP-08','/v1/admin/risk/rule/disable','L3','PUBLISHED',NOW(3),'v19'),
  ('risk.list.remove','名单移除','risk','list','remove','P-OP-08','/v1/admin/risk/list/remove','L3','PUBLISHED',NOW(3),'v19'),
  ('risk.level.history','风险等级历史','risk','level','history','P-OP-08','/v1/admin/risk/levels/{tenantId}/{mchNo}/history','L1','PUBLISHED',NOW(3),'v19'),
  ('risk.level.assess','风险等级评估','risk','level','assess','P-OP-08','/v1/admin/risk/level/assess','L3','PUBLISHED',NOW(3),'v19'),
  ('risk.hold.check','保全命中查询','risk','hold','check','P-OP-08','/v1/admin/risk/hold/check','L2','PUBLISHED',NOW(3),'v19'),
  ('job.start','任务开始','job','run','start','P-OP-11','/v1/admin/job/start','L2','PUBLISHED',NOW(3),'v19'),
  ('job.finish','任务结束','job','run','finish','P-OP-11','/v1/admin/job/finish','L2','PUBLISHED',NOW(3),'v19')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v19', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN (
    'channel.channel.read','channel.param.read','channel.capacity.read','channel.statusmap.read','channel.maintenance.read','channel.scene.read','channel.health.read','channel.appid.read','channel.category.read','channel.capability.read','channel.scene.write','channel.param.write','channel.appid.write','channel.category.write','channel.capacity.reserve','merchant.profile.detail','merchant.applyment.read','merchant.entity.read','merchant.entitytype.read','saas.subscription.write','saas.usage.write','saas.bill.adjust','saas.bill.paid','saas.bill.void','finance.recon.run','finance.recon.nextround','finance.recon.autoclose','finance.recon.fileparse','finance.recon.diffread','finance.recon.fileread','route.rule.read','route.weight.read','route.degrade.read','route.recover.write','finance.settlement.balanceread','finance.settlement.flowread','finance.settlement.voucherread','finance.payout.create','finance.payout.paid','finance.payout.fail','finance.split.create','finance.profit.bill','risk.rule.rollback','risk.rule.disable','risk.list.remove','risk.level.history','risk.level.assess','risk.hold.check','job.start','job.finish')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
