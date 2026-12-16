-- v16（S05 / 裁决 18）：租户库同名的 idempotency_record 同步 attempt 列。
-- 回滚：ALTER TABLE idempotency_record DROP COLUMN attempt_no, DROP COLUMN latest_pay_no;

ALTER TABLE `idempotency_record`
  ADD COLUMN `attempt_no` INT NOT NULL DEFAULT 1 COMMENT '最新尝试序号' AFTER `hit_count`,
  ADD COLUMN `latest_pay_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '最新支付单号' AFTER `attempt_no`;
