-- V57（P0 补全：§4.12 / §5.5 / §5.7 / §7.1 / §15.4 / §15.6 的权限码登记）。
--
-- 背景：本轮补齐的接口最初复用了"聚合码"（如三个停用接口共用一个 merchant.profile.status），
-- 触发 N-P2-6「一码一接口」门禁（scripts/check-permission-snapshot.mjs）。
-- 聚合码保留为语义标签，接口改用逐动作码，本迁移负责登记与授权。
--
-- page_ref 依据 08 页面清单附录 B；同一页面的多个动作各占一码，页面内权限粒度由角色授权区分。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  -- §4.12 号源凭证（P-OP-12 号源列表）
  ('channel.credential.read','号源凭证读取','channel','credential','read','P-OP-12','/v1/admin/source/credential/list','L1','PUBLISHED',NOW(3),'v57'),
  ('channel.credential.list','号源凭证版本列表','channel','credential','list','P-OP-12','/v1/admin/source/credential/list','L1','PUBLISHED',NOW(3),'v57'),
  ('channel.credential.expiring','号源凭证到期预警','channel','credential','expiring','P-OP-12','/v1/admin/source/credential/expiring','L1','PUBLISHED',NOW(3),'v57'),
  ('channel.credential.write','号源凭证轮换','channel','credential','write','P-OP-12','/v1/admin/source/credential','L3','PUBLISHED',NOW(3),'v57'),
  ('channel.credential.activate','号源凭证切流','channel','credential','activate','P-OP-12','/v1/admin/source/credential/activate','L3','PUBLISHED',NOW(3),'v57'),
  ('channel.channel.create','渠道新建','channel','channel','create','P-OP-01','/v1/admin/channel/create','L2','PUBLISHED',NOW(3),'v57'),
  ('channel.source.create','号源新建','channel','source','create','P-OP-12','/v1/admin/source/create','L2','PUBLISHED',NOW(3),'v57'),

  -- §5.7 费率与分润（P-OP-03 商户管理的"费率与版本"页签）
  ('rate.version.read','费率读取','rate','version','read','P-OP-03','/v1/admin/rate/list','L1','PUBLISHED',NOW(3),'v57'),
  ('rate.version.detail','费率详情','rate','version','detail','P-OP-03','/v1/admin/rate/detail','L1','PUBLISHED',NOW(3),'v57'),
  ('rate.version.trial','费率试算','rate','version','trial','P-OP-03','/v1/admin/rate/trial','L1','PUBLISHED',NOW(3),'v57'),
  ('rate.version.save','费率保存','rate','version','save','P-OP-03','/v1/admin/rate/save','L2','PUBLISHED',NOW(3),'v57'),
  ('rate.version.batch','费率批量调整','rate','version','batch','P-OP-03','/v1/admin/rate/batch','L2','PUBLISHED',NOW(3),'v57'),
  ('rate.version.approval','费率审批','rate','version','approval','P-OP-03','/v1/admin/rate/approve','L3','PUBLISHED',NOW(3),'v57'),
  ('rate.version.effect','费率生效','rate','version','effect','P-OP-03','/v1/admin/rate/effect','L3','PUBLISHED',NOW(3),'v57'),
  ('rate.version.rollback','费率回滚','rate','version','rollback','P-OP-03','/v1/admin/rate/rollback','L3','PUBLISHED',NOW(3),'v57'),
  ('rate.version.selfadjust','费率自助调价','rate','version','selfadjust','P-SP-10','/v1/partner/rate/self-adjust','L3','PUBLISHED',NOW(3),'v57'),
  ('profit.rule.read','分润规则读取','profit','rule','read','P-OP-02','/v1/admin/profit/rules','L1','PUBLISHED',NOW(3),'v57'),
  ('profit.rule.write','分润规则保存','profit','rule','write','P-OP-02','/v1/admin/profit/rules','L3','PUBLISHED',NOW(3),'v57'),
  ('finance.profit.calcchain','分润链试算','finance','profit','calcchain','P-OP-13','/v1/admin/settle/profits/calculate-chain','L2','PUBLISHED',NOW(3),'v57'),

  -- §5.5 停用作业链（P-OP-03 商户管理 / P-SP-02 名下商户）
  ('merchant.deactivate.list','停用作业单列表','merchant','deactivate','list','P-OP-03','/v1/admin/deactivate/orders','L1','PUBLISHED',NOW(3),'v57'),
  ('merchant.deactivate.detail','停用作业单详情','merchant','deactivate','detail','P-OP-03','/v1/admin/deactivate/orders/detail','L1','PUBLISHED',NOW(3),'v57'),
  ('merchant.deactivate.items','停用作业单号源清单','merchant','deactivate','items','P-OP-03','/v1/admin/deactivate/orders/items','L1','PUBLISHED',NOW(3),'v57'),
  ('merchant.deactivate.advance','停用作业单推进','merchant','deactivate','advance','P-OP-03','/v1/admin/deactivate/orders/advance','L3','PUBLISHED',NOW(3),'v57'),
  ('merchant.deactivate.approve','停用作业单审批','merchant','deactivate','approve','P-OP-03','/v1/admin/deactivate/orders/approve','L3','PUBLISHED',NOW(3),'v57'),
  ('merchant.profile.status','商户停用发起','merchant','profile','status','P-OP-03','/v1/admin/mch/status','L3','PUBLISHED',NOW(3),'v57'),
  ('merchant.sp.review','服务商停用发起','merchant','sp','review','P-OP-02','/v1/admin/sp/status','L3','PUBLISHED',NOW(3),'v57'),
  ('sp.merchant.status','服务商发起商户停用','sp','merchant','status','P-SP-02','/v1/partner/merchants/status','L3','PUBLISHED',NOW(3),'v57'),

  -- §7.1 直连商户（P-OP-04）
  ('merchant.direct.page','直连商户分页','merchant','direct','page','P-OP-04','/v1/admin/dm/page','L1','PUBLISHED',NOW(3),'v57'),
  ('merchant.direct.create','直连商户建档','merchant','direct','create','P-OP-04','/v1/admin/dm/create','L2','PUBLISHED',NOW(3),'v57'),
  ('merchant.direct.update','直连商户编辑','merchant','direct','update','P-OP-04','/v1/admin/dm/update','L2','PUBLISHED',NOW(3),'v57'),
  ('merchant.direct.resign','直连商户重新签约','merchant','direct','resign','P-OP-04','/v1/admin/dm/resign','L3','PUBLISHED',NOW(3),'v57'),
  ('merchant.direct.combinedisable','直连关合单','merchant','direct','combinedisable','P-OP-04','/v1/admin/dm/combine/disable','L3','PUBLISHED',NOW(3),'v57'),
  ('merchant.direct.status','直连商户停用','merchant','direct','status','P-OP-04','/v1/admin/dm/status','L3','PUBLISHED',NOW(3),'v57'),
  ('merchant.direct.close','直连商户注销','merchant','direct','close','P-OP-04','/v1/admin/dm/close','L3','PUBLISHED',NOW(3),'v57'),
  ('merchant.direct.write','直连商户写（聚合标签）','merchant','direct','write','P-OP-04','/v1/admin/dm','L3','PUBLISHED',NOW(3),'v57'),

  -- 商户建档 / KYC / 保证金（P-OP-03）
  ('merchant.profile.create','商户建档','merchant','profile','create','P-OP-03','/v1/admin/mch/create','L2','PUBLISHED',NOW(3),'v57'),
  ('merchant.kyc.read','KYC 详情','merchant','kyc','read','P-OP-03','/v1/admin/kyc/detail','L1','PUBLISHED',NOW(3),'v57'),
  ('merchant.kyc.submit','KYC 提交','merchant','kyc','submit','P-OP-03','/v1/admin/kyc/submit','L2','PUBLISHED',NOW(3),'v57'),
  ('merchant.kyc.approve','KYC 通过','merchant','kyc','approve','P-OP-03','/v1/admin/kyc/approve','L3','PUBLISHED',NOW(3),'v57'),
  ('merchant.kyc.reject','KYC 驳回','merchant','kyc','reject','P-OP-03','/v1/admin/kyc/reject','L3','PUBLISHED',NOW(3),'v57'),
  ('finance.guarantee.read','保证金查看','finance','guarantee','read','P-OP-03','/v1/admin/mch/guarantee','L1','PUBLISHED',NOW(3),'v57'),
  ('finance.guarantee.pay','保证金缴纳','finance','guarantee','pay','P-OP-03','/v1/admin/mch/guarantee/pay','L3','PUBLISHED',NOW(3),'v57'),
  ('finance.guarantee.freeze','保证金冻结','finance','guarantee','freeze','P-OP-03','/v1/admin/mch/guarantee/freeze','L3','PUBLISHED',NOW(3),'v57'),
  ('finance.guarantee.deduct','保证金扣划','finance','guarantee','deduct','P-OP-03','/v1/admin/mch/guarantee/deduct','L3','PUBLISHED',NOW(3),'v57'),
  ('finance.guarantee.refund','保证金退还','finance','guarantee','refund','P-OP-03','/v1/admin/mch/guarantee/refund','L3','PUBLISHED',NOW(3),'v57'),

  -- 对账与异常单（P-OP-07 / P-OP-06）
  ('finance.recon.batchcreate','对账批次创建','finance','recon','batchcreate','P-OP-07','/v1/admin/recon/batches','L2','PUBLISHED',NOW(3),'v57'),
  ('finance.recon.diffhandle','对账差异处置','finance','recon','diffhandle','P-OP-07','/v1/admin/recon/diffs/handle','L3','PUBLISHED',NOW(3),'v57'),
  ('trade.abnormal.close','异常单关闭','trade','abnormal','close','P-OP-06','/v1/admin/trade/abnormal/close','L2','PUBLISHED',NOW(3),'v57'),
  ('trade.abnormal.dispose','异常单处置','trade','abnormal','dispose','P-OP-06','/v1/admin/trade/abnormal/dispose','L3','PUBLISHED',NOW(3),'v57'),

  -- §15.4 任务定义（P-OP-11 平台治理）
  ('job.definition.get','任务定义详情','job','definition','get','P-OP-11','/v1/admin/job/definition','L1','PUBLISHED',NOW(3),'v57'),
  ('job.definition.create','任务定义新建','job','definition','create','P-OP-11','/v1/admin/job/definition/create','L2','PUBLISHED',NOW(3),'v57'),
  ('job.definition.edit','任务定义编辑','job','definition','edit','P-OP-11','/v1/admin/job/definition/edit','L2','PUBLISHED',NOW(3),'v57'),
  ('job.definition.disable','任务定义停用','job','definition','disable','P-OP-11','/v1/admin/job/definition/disable','L2','PUBLISHED',NOW(3),'v57'),
  ('job.definition.enable','任务定义启用','job','definition','enable','P-OP-11','/v1/admin/job/definition/enable','L2','PUBLISHED',NOW(3),'v57'),
  ('job.definition.copy','任务定义复制','job','definition','copy','P-OP-11','/v1/admin/job/definition/copy','L2','PUBLISHED',NOW(3),'v57'),

  -- §15.6 日志中心（P-OP-11 平台治理的审计页签）
  ('gov.audit.log.search','日志检索','gov','audit.log','search','P-OP-11','/v1/admin/logs/{category}','L1','PUBLISHED',NOW(3),'v57'),
  ('gov.audit.log.detail','日志详情','gov','audit.log','detail','P-OP-11','/v1/admin/logs/{category}/detail','L2','PUBLISHED',NOW(3),'v57'),
  ('gov.audit.log.trace','日志链路视图','gov','audit.log','trace','P-OP-11','/v1/admin/logs/trace/{traceId}','L2','PUBLISHED',NOW(3),'v57'),
  ('gov.audit.log.chainverify','日志哈希链校验','gov','audit.log','chainverify','P-OP-11','/v1/admin/logs/chain/verify','L2','PUBLISHED',NOW(3),'v57'),
  ('gov.audit.log.categories','日志类别枚举','gov','audit.log','categories','P-OP-11','/v1/admin/logs/categories','L1','PUBLISHED',NOW(3),'v57'),
  ('gov.audit.read','审计日志读取（聚合标签）','gov','audit','read','P-OP-11','/v1/admin/logs','L1','PUBLISHED',NOW(3),'v57'),

  -- 租户建档（P-OP-14）
  ('saas.tenant.create','租户建档','saas','tenant','create','P-OP-14','/v1/admin/govern/tenants/create','L3','PUBLISHED',NOW(3),'v57')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

-- 平台运营 ADMIN（tenant=0）授予全部平台侧码。
INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v57', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN (
     'channel.credential.read','channel.credential.list','channel.credential.expiring',
     'channel.credential.write','channel.credential.activate',
     'channel.channel.create','channel.source.create',
     'rate.version.read','rate.version.detail','rate.version.trial','rate.version.save',
     'rate.version.batch','rate.version.approval','rate.version.effect','rate.version.rollback',
     'rate.version.selfadjust','profit.rule.read','profit.rule.write','finance.profit.calcchain',
     'merchant.deactivate.list','merchant.deactivate.detail','merchant.deactivate.items',
     'merchant.deactivate.advance','merchant.deactivate.approve',
     'merchant.profile.status','merchant.sp.review','sp.merchant.status',
     'merchant.direct.page','merchant.direct.create','merchant.direct.update',
     'merchant.direct.resign','merchant.direct.combinedisable','merchant.direct.status',
     'merchant.direct.close','merchant.direct.write',
     'merchant.profile.create','merchant.kyc.read','merchant.kyc.submit',
     'merchant.kyc.approve','merchant.kyc.reject',
     'finance.guarantee.read','finance.guarantee.pay','finance.guarantee.freeze',
     'finance.guarantee.deduct','finance.guarantee.refund',
     'finance.recon.batchcreate','finance.recon.diffhandle',
     'trade.abnormal.close','trade.abnormal.dispose',
     'job.definition.get','job.definition.create','job.definition.edit',
     'job.definition.disable','job.definition.enable','job.definition.copy',
     'gov.audit.log.search','gov.audit.log.detail','gov.audit.log.trace',
     'gov.audit.log.chainverify','gov.audit.log.categories','gov.audit.read',
     'saas.tenant.create')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';

-- 服务商管理员模板（tenant=0）授予 SP 侧两码。
INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, p.perm_code, 'v57', NOW(3)
FROM `role` r JOIN `permission_code` p
  ON r.tenant_id = '0' AND r.role_code = 'SP_ADMIN'
 AND p.perm_code IN ('sp.merchant.status','rate.version.selfadjust');
