-- V92（S05 / 裁决 18）：同一商户订单号允许重付，落新支付单（attempt_no）。
-- 回滚：
--   ALTER TABLE pay_order DROP INDEX idx_4, DROP COLUMN attempt_no;
--   ALTER TABLE idempotency_record DROP COLUMN attempt_no, DROP COLUMN latest_pay_no;

ALTER TABLE `pay_order`
  ADD COLUMN `attempt_no` INT NOT NULL DEFAULT 1
      COMMENT '第几次支付尝试（失败/关闭后同单号重付递增）' AFTER `biz_type`,
  ADD KEY `idx_4` (`tenant_id`, `mch_no`, `out_trade_no`, `attempt_no`);

ALTER TABLE `idempotency_record`
  ADD COLUMN `attempt_no` INT NOT NULL DEFAULT 1 COMMENT '最新尝试序号' AFTER `hit_count`,
  ADD COLUMN `latest_pay_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '最新支付单号' AFTER `attempt_no`;
