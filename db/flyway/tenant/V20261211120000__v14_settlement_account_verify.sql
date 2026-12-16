-- v14（F09）：结算账户申请 / 双人复核 / T+1 生效留痕。
-- 只在 settlement_account 上补留痕列；"同一主体至多一条 EFFECTIVE + 一条 PENDING"由服务层在
-- mch_profile / sp_profile 行锁内保证（该表无 v1 所述的唯一键）。

ALTER TABLE `settlement_account`
  ADD COLUMN `applicant` VARCHAR(64) NULL DEFAULT NULL COMMENT '申请人' AFTER `change_ref`,
  ADD COLUMN `confirmation_id` BIGINT NULL DEFAULT NULL COMMENT '双人确认单 id' AFTER `applicant`,
  ADD COLUMN `applied_at` DATETIME(3) NULL DEFAULT NULL COMMENT '申请时间' AFTER `confirmation_id`,
  ADD COLUMN `reviewed_at` DATETIME(3) NULL DEFAULT NULL COMMENT '复核通过时间' AFTER `applied_at`,
  ADD COLUMN `verify_result` VARCHAR(16) NULL DEFAULT NULL COMMENT '验真结果（NAME_MATCHED）' AFTER `reviewed_at`,
  ADD COLUMN `remark` VARCHAR(256) NULL DEFAULT NULL COMMENT '备注' AFTER `verify_result`;
