-- V15：F-02 新增管理端权限码注册 + 授予内置 ADMIN 角色
-- 说明：令牌里的 permissions 来自 role_permission；只加代码不授权会导致管理端全 403。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('channel.capability.write','渠道能力位维护','channel','capability','write',NULL,'/v1/admin/channel/capability','L2','PUBLISHED',NOW(3),'v15'),
  ('channel.config.write','渠道配置维护','channel','config','write',NULL,'/v1/admin/channel/*','L2','PUBLISHED',NOW(3),'v15'),
  ('channel.maintenance.write','维护窗口维护','channel','maintenance','write',NULL,'/v1/admin/channel/maintain-window','L2','PUBLISHED',NOW(3),'v15'),
  ('channel.capacity.write','号源容量维护','channel','capacity','write',NULL,'/v1/admin/source/capacity','L2','PUBLISHED',NOW(3),'v15'),
  ('channel.cost.write','渠道成本维护','channel','cost','write',NULL,'/v1/admin/source/cost-version','L2','PUBLISHED',NOW(3),'v15'),
  ('route.weight.write','路由权重维护','route','weight','write',NULL,'/v1/admin/route/weight','L2','PUBLISHED',NOW(3),'v15'),
  ('route.degrade.write','路由降级操作','route','degrade','write',NULL,'/v1/admin/route/degrade','L3','PUBLISHED',NOW(3),'v15'),
  ('finance.profit.write','分润确认与出账','finance','profit','write',NULL,'/v1/admin/settle/profit/*','L3','PUBLISHED',NOW(3),'v15'),
  ('finance.invoice.read','发票查询','finance','invoice','read',NULL,'/v1/admin/settle/invoices','L1','PUBLISHED',NOW(3),'v15'),
  ('finance.payout.read','划付查询','finance','payout','read',NULL,'/v1/admin/settle/payouts','L1','PUBLISHED',NOW(3),'v15'),
  ('risk.list.write','名单维护','risk','list','write',NULL,'/v1/admin/risk/list','L3','PUBLISHED',NOW(3),'v15'),
  ('risk.evaluate','风控试算','risk','evaluate','execute',NULL,'/v1/admin/risk/evaluate','L2','PUBLISHED',NOW(3),'v15'),
  ('risk.level.read','风险等级查询','risk','level','read',NULL,'/v1/admin/risk/levels','L1','PUBLISHED',NOW(3),'v15'),
  ('risk.level.write','风险等级调整','risk','level','write',NULL,'/v1/admin/risk/level/*','L3','PUBLISHED',NOW(3),'v15'),
  ('risk.inspection.read','风控巡检查询','risk','inspection','read',NULL,'/v1/admin/risk/inspections','L1','PUBLISHED',NOW(3),'v15'),
  ('risk.inspection.write','风控巡检执行','risk','inspection','write',NULL,'/v1/admin/risk/inspection','L2','PUBLISHED',NOW(3),'v15'),
  ('risk.aml.read','AML 报送查询','risk','aml','read',NULL,'/v1/admin/risk/aml','L1','PUBLISHED',NOW(3),'v15'),
  ('risk.aml.write','AML 报送提交','risk','aml','write',NULL,'/v1/admin/risk/aml/report','L3','PUBLISHED',NOW(3),'v15'),
  ('gov.ticket.read','工单查询','gov','ticket','read',NULL,'/v1/admin/govern/tickets','L1','PUBLISHED',NOW(3),'v15'),
  ('gov.alert.read','告警查询','gov','alert','read',NULL,'/v1/admin/govern/alerts','L1','PUBLISHED',NOW(3),'v15'),
  ('gov.alert.write','告警处置','gov','alert','write',NULL,'/v1/admin/govern/alerts/ack','L2','PUBLISHED',NOW(3),'v15'),
  ('gov.approval.read','审批单查询','gov','approval','read',NULL,'/v1/admin/govern/approvals','L1','PUBLISHED',NOW(3),'v15'),
  ('notify.message.read','通知消息查询','notify','message','read',NULL,'/v1/admin/notify/messages','L1','PUBLISHED',NOW(3),'v15'),
  ('notify.message.resend','通知重投','notify','message','resend',NULL,'/v1/admin/notify/resend','L2','PUBLISHED',NOW(3),'v15'),
  ('notify.endpoint.write','通知端点维护','notify','endpoint','write',NULL,'/v1/admin/notify/endpoint/status','L2','PUBLISHED',NOW(3),'v15'),
  ('job.definition.read','任务定义查询','job','definition','read',NULL,'/v1/admin/job/definitions','L1','PUBLISHED',NOW(3),'v15'),
  ('job.execute','任务执行/起止','job','run','execute',NULL,'/v1/admin/job/*','L3','PUBLISHED',NOW(3),'v15'),
  ('job.rerun','任务重跑','job','run','rerun',NULL,'/v1/admin/job/rerun','L3','PUBLISHED',NOW(3),'v15'),
  ('merchant.apply.review','进件审核推进','merchant','apply','review',NULL,'/v1/admin/mch/apply/advance','L2','PUBLISHED',NOW(3),'v15')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), status = 'PUBLISHED';

INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v15', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN (
    'channel.capability.write','channel.config.write','channel.maintenance.write',
    'channel.capacity.write','channel.cost.write','route.weight.write','route.degrade.write',
    'finance.profit.write','finance.invoice.read','finance.payout.read','risk.list.write',
    'risk.evaluate','risk.level.read','risk.level.write','risk.inspection.read',
    'risk.inspection.write','risk.aml.read','risk.aml.write','gov.ticket.read','gov.alert.read',
    'gov.alert.write','gov.approval.read','notify.message.read','notify.message.resend',
    'notify.endpoint.write','job.definition.read','job.execute','job.rerun','merchant.apply.review')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
