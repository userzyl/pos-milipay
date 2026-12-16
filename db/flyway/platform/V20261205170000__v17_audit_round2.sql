-- V17：第二轮审计修复（P1-5 / P1-7 / P2-3）
-- 1) recon_detail 增加业务幂等键 (batch_no, pay_no)，重复执行不得重复落明细；
-- 2) payout_order 增加划付账户绑定 mch_no/account_no，用于 in_transit 与保全作用域；
-- 3) abnormal_order 增加 reason_code，24h 自动终态写入 AUTO_TIMEOUT。

ALTER TABLE `recon_detail`
    ADD UNIQUE KEY `uk_2` (`settle_date`,`batch_no`,`pay_no`);

ALTER TABLE `payout_order`
    ADD COLUMN `mch_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '划付商户（in_transit/保全作用域）' AFTER `tenant_id`,
    ADD COLUMN `account_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '账户号（与 payee_account_no 脱敏展示分离）' AFTER `mch_no`;

ALTER TABLE `abnormal_order`
    ADD COLUMN `reason_code` VARCHAR(16) NULL DEFAULT NULL COMMENT '处置/自动终态理由码（AUTO_TIMEOUT 等）' AFTER `resolution`;
