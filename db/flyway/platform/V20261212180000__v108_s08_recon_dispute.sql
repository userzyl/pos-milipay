-- V108（S08 主体建设 / 09 清单 §9.8 + 37 号报告 §5 S08 缺口）
-- 范围：① recon_diff 五动作必填项与处置快照、查单收敛联动标记；② T-11 拉取 cron 对齐 W19/A17；
--       ③ 调账/争议端点权限码种子（授平台内置 ADMIN）。
-- 边界：不改任何既有迁移脚本；dispute_case / chargeback_case 表 V4 已建，本迁移不重建。
-- 回滚：
--   ALTER TABLE `recon_diff`
--     DROP COLUMN `handler`, DROP COLUMN `hold_expect_at`, DROP COLUMN `writeoff_owner`,
--     DROP COLUMN `ignore_reason`, DROP COLUMN `manual_ticket_no`, DROP COLUMN `manual_owner`,
--     DROP COLUMN `before_json`, DROP COLUMN `after_json`,
--     DROP COLUMN `linkage_flag`, DROP COLUMN `linkage_detail`;
--   UPDATE `job_definition` SET cron_expr='0 30 2 * * ?', updated_by='v108-rollback' WHERE job_code='T-11';
--   DELETE FROM role_permission WHERE perm_code IN ('finance.adjust.write','finance.adjust.execute',
--     'dispute.case.write','dispute.case.freeze','dispute.case.evidence','dispute.case.adjudicate','dispute.case.read');
--   DELETE FROM permission_code WHERE perm_code IN ('finance.adjust.write','finance.adjust.execute',
--     'dispute.case.write','dispute.case.freeze','dispute.case.evidence','dispute.case.adjudicate','dispute.case.read');

-- ① recon_diff：五动作必填项（§11.3）+ 处置前后快照 + 查单收敛联动标记
--    handler 为既有 PO 字段缺失列的补齐（ReconDiffPO.handler 在 V5 建表时遗漏，V108 补上）。
ALTER TABLE `recon_diff`
  ADD COLUMN `handler` VARCHAR(64) NULL DEFAULT NULL COMMENT '处置人（handle 动作操作人）' AFTER `handled_at`,
  ADD COLUMN `hold_expect_at` DATETIME(3) NULL DEFAULT NULL COMMENT '预计处理时间（HOLD 必填，§11.3 挂账）' AFTER `handler`,
  ADD COLUMN `writeoff_owner` VARCHAR(16) NULL DEFAULT NULL COMMENT '销账责任方 PLATFORM/CHANNEL/MERCHANT（WRITE_OFF 必填）' AFTER `hold_expect_at`,
  ADD COLUMN `ignore_reason` VARCHAR(16) NULL DEFAULT NULL COMMENT '人工忽略理由（固定枚举 ALREADY_IGNORED/AMOUNT_MISMATCH/DUPLICATE_POSTING，IGNORE 必填）' AFTER `writeoff_owner`,
  ADD COLUMN `manual_ticket_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '转人工工单号（TRANSFER_MANUAL 必填）' AFTER `ignore_reason`,
  ADD COLUMN `manual_owner` VARCHAR(64) NULL DEFAULT NULL COMMENT '转人工归属人（TRANSFER_MANUAL 必填）' AFTER `manual_ticket_no`,
  ADD COLUMN `before_json` TEXT NULL COMMENT '处置前快照（§11.3 处置前后留痕）' AFTER `manual_owner`,
  ADD COLUMN `after_json` TEXT NULL COMMENT '处置后快照' AFTER `before_json`,
  ADD COLUMN `linkage_flag` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '查单收敛联动标记（掉单/漏单/状态不符/重复入账置 1）' AFTER `after_json`,
  ADD COLUMN `linkage_detail` VARCHAR(255) NULL COMMENT '联动查单结果留痕（TradeQueryApi 当前状态快照）' AFTER `linkage_flag`;

-- ② 渠道账单拉取时点：W19 微信每日 10 点后出昨日账单、A17 支付宝次日 9 点前出账——
--    T-11 原 cron 02:30 早于两渠道出账时点，改为每日 10:30（双渠道口径均满足）。
--    解析/比对/入池/归档（T-12/T-13/T-14/T-16）在次日凌晨顺延执行，链路时序不变。
UPDATE `job_definition`
   SET cron_expr = '0 30 10 * * ?', updated_by = 'v108'
 WHERE job_code = 'T-11' AND cron_expr = '0 30 2 * * ?';

-- ③ 调账端点（/v1/admin/recon/adjust 三端点）与争议端点权限码。
--    说明：种子中已有 finance.adjust.create / finance.adjust.review（V16），但 create 已被
--    /v1/admin/settle/ledger/post 占用（一码一接口），故调账建单端点新增 finance.adjust.write，
--    执行端点新增 finance.adjust.execute；review 端点复用未占用的 finance.adjust.review。
--    回滚段见文件头。
INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('finance.adjust.write','对账调账建单','finance','adjust','write','P-OP-07','/v1/admin/recon/adjust','L3','PUBLISHED',NOW(3),'v108'),
  ('finance.adjust.execute','对账调账执行','finance','adjust','execute','P-OP-07','/v1/admin/recon/adjust/execute','L3','PUBLISHED',NOW(3),'v108'),
  ('dispute.case.write','争议建案','dispute','case','write','P-OP-07','/v1/admin/dispute/cases','L3','PUBLISHED',NOW(3),'v108'),
  ('dispute.case.freeze','争议冻结','dispute','case','freeze','P-OP-07','/v1/admin/dispute/case/freeze','L3','PUBLISHED',NOW(3),'v108'),
  ('dispute.case.evidence','争议举证','dispute','case','evidence','P-OP-07','/v1/admin/dispute/case/evidence','L2','PUBLISHED',NOW(3),'v108'),
  ('dispute.case.adjudicate','争议裁定','dispute','case','adjudicate','P-OP-07','/v1/admin/dispute/case/adjudicate','L3','PUBLISHED',NOW(3),'v108'),
  ('dispute.case.read','争议台账查询','dispute','case','read','P-OP-07','/v1/admin/dispute/cases','L1','PUBLISHED',NOW(3),'v108');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v108', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('finance.adjust.write','finance.adjust.execute',
                     'dispute.case.write','dispute.case.freeze','dispute.case.evidence',
                     'dispute.case.adjudicate','dispute.case.read')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
