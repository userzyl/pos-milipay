-- V112：权限码一码一接口拆分 + finance.adjust.review 补种。
-- 背景：权限快照门禁（03 §8.1 门禁 2）要求一个权限码只对应一个 operation；
--       本轮把复用码拆为独立码，并补齐此前未注册的 finance.adjust.review。
-- 回滚：删除本文件新增的 permission_code / role_permission 行（列表见末行注释）。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('channel.mapping.preview','存量迁移预览','channel','mapping','preview','P-OP-17','/v1/admin/channel-mapping/migrate-preview','L2','PUBLISHED',NOW(3),'v112'),
  ('merchant.channelmapping.status','映射台账状态变更','merchant','channelmapping','status','P-OP-03','/v1/admin/channel-mapping/{id}/status','L3','PUBLISHED',NOW(3),'v112'),
  ('merchant.channelmapping.expire','映射台账失效','merchant','channelmapping','expire','P-OP-03','/v1/admin/channel-mapping/{id}/expire','L3','PUBLISHED',NOW(3),'v112'),
  ('merchant.channelmapping.token','映射台账令牌登记','merchant','channelmapping','token','P-OP-03','/v1/admin/channel-mapping/{id}/token','L3','PUBLISHED',NOW(3),'v112'),
  ('merchant.qualification.expiring','资质到期清单','merchant','qualification','expiring','P-OP-03','/v1/admin/mch/qualification-expiring','L1','PUBLISHED',NOW(3),'v112'),
  ('finance.profitbill.legacyread','存量分润清单查询','finance','profitbill','legacyread','P-OP-13','/v1/admin/settle/profit/bill/legacy-balance','L1','PUBLISHED',NOW(3),'v112'),
  ('finance.profitbill.legacyreassign','存量分润改派','finance','profitbill','legacyreassign','P-OP-13','/v1/admin/settle/profit/bill/legacy-balance/reassign','L3','PUBLISHED',NOW(3),'v112'),
  ('finance.profitbill.legacyvoid','存量分润作废','finance','profitbill','legacyvoid','P-OP-13','/v1/admin/settle/profit/bill/legacy-balance/void','L3','PUBLISHED',NOW(3),'v112'),
  ('finance.recon.diffprepare','对账差异处置前置','finance','recon','diffprepare','P-OP-07','/v1/admin/recon/diff/{diffNo}/prepare','L2','PUBLISHED',NOW(3),'v112'),
  ('finance.payout.receipt','划付回单登记','finance','payout','receipt','P-OP-07','/v1/admin/settle/payouts/receipt','L2','PUBLISHED',NOW(3),'v112'),
  ('finance.payout.receiptmatch','划付回单核对','finance','payout','receiptmatch','P-OP-07','/v1/admin/settle/payouts/receipt/match','L3','PUBLISHED',NOW(3),'v112'),
  ('finance.payout.returned','划付退票','finance','payout','returned','P-OP-07','/v1/admin/settle/payouts/returned','L3','PUBLISHED',NOW(3),'v112'),
  ('finance.splitreceiver.auth','分账接收方授权变更','finance','splitreceiver','auth','P-OP-13','/v1/admin/settle/split-receivers/auth','L3','PUBLISHED',NOW(3),'v112'),
  ('finance.withdraw.review','提现复核','finance','withdraw','review','P-OP-13','/v1/admin/settle/withdraws/review','L3','PUBLISHED',NOW(3),'v112'),
  ('finance.withdraw.submit','提现提交划付','finance','withdraw','submit','P-OP-13','/v1/admin/settle/withdraws/submit','L3','PUBLISHED',NOW(3),'v112'),
  ('finance.withdraw.paid','提现到账','finance','withdraw','paid','P-OP-13','/v1/admin/settle/withdraws/paid','L3','PUBLISHED',NOW(3),'v112'),
  ('finance.withdraw.failed','提现失败回执','finance','withdraw','failed','P-OP-13','/v1/admin/settle/withdraws/failed','L3','PUBLISHED',NOW(3),'v112'),
  ('dispute.case.detail','争议案件详情','dispute','case','detail','P-OP-07','/v1/admin/dispute/cases/{caseNo}','L1','PUBLISHED',NOW(3),'v112'),
  ('finance.adjust.review','调账复核','finance','adjust','review','P-OP-07','/v1/admin/recon/adjust/review','L3','PUBLISHED',NOW(3),'v112')
ON DUPLICATE KEY UPDATE `perm_name` = VALUES(`perm_name`);

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v112', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('channel.mapping.preview','merchant.channelmapping.status',
     'merchant.channelmapping.expire','merchant.channelmapping.token',
     'merchant.qualification.expiring','finance.profitbill.legacyread',
     'finance.profitbill.legacyreassign','finance.profitbill.legacyvoid',
     'finance.recon.diffprepare','finance.payout.receipt','finance.payout.receiptmatch',
     'finance.payout.returned','finance.splitreceiver.auth','finance.withdraw.review',
     'finance.withdraw.submit','finance.withdraw.paid','finance.withdraw.failed',
     'dispute.case.detail','finance.adjust.review')
WHERE r.role_code = 'ADMIN' AND r.tenant_id = '0';
-- 回滚：DELETE role_permission/permission_code WHERE perm_code IN (上方 19 个码)
