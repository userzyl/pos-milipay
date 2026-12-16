-- V16：F-02 / P1-1 / P2-6 权限码注册收口
-- 1) 补齐控制器注解已使用但未注册的 17 个码（V15 只有 29 个新码，基线种子仅 5 个）；
-- 2) Q-17：ticket.write 统一为三段码 gov.ticket.write；
-- 3) P0-2：司法保全/取证/协查/处置 10 个逐接口码；
-- 4) 全部授予内置 ADMIN（tenant 0），新库管理端登录不再 403。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('channel.account.online','渠道账户上线','channel','account','online','P-OP-01','/v1/admin/source/status','L3','PUBLISHED',NOW(3),'v16'),
  ('channel.cost.read','渠道成本查询','channel','cost','read','P-OP-12','/v1/admin/source/cost-versions','L2','PUBLISHED',NOW(3),'v16'),
  ('channel.source.read','号源查询','channel','source','read','P-OP-12','/v1/admin/source/list','L1','PUBLISHED',NOW(3),'v16'),
  ('finance.adjust.create','调账创建','finance','adjust','create','P-OP-07','/v1/admin/settle/ledger/post','L3','PUBLISHED',NOW(3),'v16'),
  ('finance.invoice.write','发票开具/作废','finance','invoice','write','P-OP-07','/v1/admin/settle/invoice','L3','PUBLISHED',NOW(3),'v16'),
  ('finance.profit.read','分润查询','finance','profit','read','P-OP-13','/v1/admin/settle/profits','L1','PUBLISHED',NOW(3),'v16'),
  ('finance.recon.read','对账查询','finance','recon','read','P-OP-07','/v1/admin/recon/*','L1','PUBLISHED',NOW(3),'v16'),
  ('finance.settlement.confirm','结算确认/分账','finance','settlement','confirm','P-OP-07','/v1/admin/settle/*','L3','PUBLISHED',NOW(3),'v16'),
  ('gov.actas.apply','代操作申请','gov','actas','apply','P-OP-11','/v1/admin/view-as','L2','PUBLISHED',NOW(3),'v16'),
  ('gov.ticket.write','工单处理','gov','ticket','write','P-OP-11','/v1/admin/govern/tickets','L1','PUBLISHED',NOW(3),'v16'),
  ('merchant.profile.write','商户资料维护','merchant','profile','write','P-OP-03','/v1/admin/merchant/entity/*','L2','PUBLISHED',NOW(3),'v16'),
  ('risk.list.read','名单查询','risk','list','read','P-OP-08','/v1/admin/risk/lists','L1','PUBLISHED',NOW(3),'v16'),
  ('risk.rule.read','风控规则查询','risk','rule','read','P-OP-08','/v1/admin/risk/rules','L1','PUBLISHED',NOW(3),'v16'),
  ('risk.rule.update','风控规则维护','risk','rule','update','P-OP-08','/v1/admin/risk/rule','L3','PUBLISHED',NOW(3),'v16'),
  ('route.decision.read','路由决策查询','route','decision','read','P-OP-05','/v1/admin/route/*','L1','PUBLISHED',NOW(3),'v16'),
  ('route.rule.write','路由规则维护','route','rule','write','P-OP-05','/v1/admin/route/rule','L2','PUBLISHED',NOW(3),'v16'),
  ('saas.plan.read','套餐查询','saas','plan','read','P-OP-10','/v1/admin/govern/plans','L1','PUBLISHED',NOW(3),'v16'),
  ('saas.tenant.read','租户权益查询','saas','tenant','read','P-OP-14','/v1/admin/govern/entitlements','L1','PUBLISHED',NOW(3),'v16'),
  ('risk.hold.read','司法保全查询','risk','hold','read','P-OP-08','/v1/admin/risk/holds','L2','PUBLISHED',NOW(3),'v16'),
  ('risk.hold.write','司法保全登记','risk','hold','write','P-OP-08','/v1/admin/risk/hold','L3','PUBLISHED',NOW(3),'v16'),
  ('risk.hold.release','司法保全解除','risk','hold','release','P-OP-08','/v1/admin/risk/hold/release','L3','PUBLISHED',NOW(3),'v16'),
  ('risk.evidence.read','取证包查询','risk','evidence','read','P-OP-08','/v1/admin/risk/evidences','L2','PUBLISHED',NOW(3),'v16'),
  ('risk.evidence.write','取证包生成','risk','evidence','write','P-OP-08','/v1/admin/risk/evidence','L3','PUBLISHED',NOW(3),'v16'),
  ('risk.judicial.read','司法协查查询','risk','judicial','read','P-OP-08','/v1/admin/risk/judicial','L2','PUBLISHED',NOW(3),'v16'),
  ('risk.judicial.write','司法协查登记','risk','judicial','write','P-OP-08','/v1/admin/risk/judicial','L3','PUBLISHED',NOW(3),'v16'),
  ('risk.judicial.execute','司法协查执行','risk','judicial','execute','P-OP-08','/v1/admin/risk/judicial/execute','L3','PUBLISHED',NOW(3),'v16'),
  ('risk.disposition.read','风险处置查询','risk','disposition','read','P-OP-08','/v1/admin/risk/dispositions','L2','PUBLISHED',NOW(3),'v16'),
  ('risk.disposition.write','风险处置登记','risk','disposition','write','P-OP-08','/v1/admin/risk/disposition','L3','PUBLISHED',NOW(3),'v16'),
  ('finance.recon.write','对账执行/回写','finance','recon','write','P-OP-07','/v1/admin/recon/*','L3','PUBLISHED',NOW(3),'v16'),
  ('finance.settlement.write','结算生成','finance','settlement','write','P-OP-07','/v1/admin/settle/orders/*','L3','PUBLISHED',NOW(3),'v16'),
  ('finance.payout.submit','划付创建/提交','finance','payout','submit','P-OP-07','/v1/admin/settle/payouts/*','L3','PUBLISHED',NOW(3),'v16'),
  ('finance.payout.review','划付复核','finance','payout','review','P-OP-07','/v1/admin/settle/payouts/review','L3','PUBLISHED',NOW(3),'v16'),
  ('saas.bill.write','SaaS 账单出账/调整','saas','bill','write','P-OP-15','/v1/admin/govern/saas/*','L3','PUBLISHED',NOW(3),'v16'),
  ('trade.abnormal.write','异常单处置关闭','trade','abnormal','write','P-OP-06','/v1/admin/trade/abnormal/close','L2','PUBLISHED',NOW(3),'v16')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

-- V15 及基线已注册但 page_ref 为空的码补齐 08 页面映射，供三方快照门禁比对。
UPDATE `permission_code`
SET page_ref = CASE perm_code
  WHEN 'channel.capability.write' THEN 'P-OP-01'
  WHEN 'channel.config.write' THEN 'P-OP-01'
  WHEN 'channel.maintenance.write' THEN 'P-OP-01'
  WHEN 'channel.capacity.write' THEN 'P-OP-12'
  WHEN 'channel.cost.write' THEN 'P-OP-12'
  WHEN 'route.weight.write' THEN 'P-OP-05'
  WHEN 'route.degrade.write' THEN 'P-OP-05'
  WHEN 'finance.profit.write' THEN 'P-OP-13'
  WHEN 'finance.invoice.read' THEN 'P-OP-07'
  WHEN 'finance.payout.read' THEN 'P-OP-07'
  WHEN 'risk.list.write' THEN 'P-OP-08'
  WHEN 'risk.evaluate' THEN 'P-OP-08'
  WHEN 'risk.level.read' THEN 'P-OP-08'
  WHEN 'risk.level.write' THEN 'P-OP-08'
  WHEN 'risk.inspection.read' THEN 'P-OP-08'
  WHEN 'risk.inspection.write' THEN 'P-OP-08'
  WHEN 'risk.aml.read' THEN 'P-OP-08'
  WHEN 'risk.aml.write' THEN 'P-OP-08'
  WHEN 'gov.ticket.read' THEN 'P-OP-11'
  WHEN 'gov.ticket.write' THEN 'P-OP-11'
  WHEN 'gov.alert.read' THEN 'P-OP-11'
  WHEN 'gov.alert.write' THEN 'P-OP-11'
  WHEN 'gov.approval.read' THEN 'P-OP-11'
  WHEN 'notify.message.read' THEN 'P-OP-11'
  WHEN 'notify.message.resend' THEN 'P-OP-11'
  WHEN 'notify.endpoint.write' THEN 'P-OP-11'
  WHEN 'job.definition.read' THEN 'P-OP-11'
  WHEN 'job.execute' THEN 'P-OP-11'
  WHEN 'job.rerun' THEN 'P-OP-11'
  WHEN 'merchant.apply.review' THEN 'P-OP-03'
  ELSE page_ref
END
WHERE perm_code IN (
  'channel.capability.write','channel.config.write','channel.maintenance.write',
  'channel.capacity.write','channel.cost.write','route.weight.write','route.degrade.write',
  'finance.profit.write','finance.invoice.read','finance.payout.read','risk.list.write',
  'risk.evaluate','risk.level.read','risk.level.write','risk.inspection.read',
  'risk.inspection.write','risk.aml.read','risk.aml.write','gov.ticket.read','gov.ticket.write',
  'gov.alert.read','gov.alert.write','gov.approval.read','notify.message.read',
  'notify.message.resend','notify.endpoint.write','job.definition.read','job.execute',
  'job.rerun','merchant.apply.review');

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v16', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN (
    'channel.account.online','channel.cost.read','channel.source.read',
    'finance.adjust.create','finance.invoice.write','finance.profit.read',
    'finance.recon.read','finance.settlement.confirm','gov.actas.apply','gov.ticket.write',
    'merchant.profile.write','risk.list.read','risk.rule.read','risk.rule.update',
    'route.decision.read','route.rule.write','saas.plan.read','saas.tenant.read',
    'risk.hold.read','risk.hold.write','risk.hold.release','risk.evidence.read',
    'risk.evidence.write','risk.judicial.read','risk.judicial.write','risk.judicial.execute',
    'risk.disposition.read','risk.disposition.write',
    'finance.recon.write','finance.settlement.write','finance.payout.submit',
    'finance.payout.review','saas.bill.write','trade.abnormal.write')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
