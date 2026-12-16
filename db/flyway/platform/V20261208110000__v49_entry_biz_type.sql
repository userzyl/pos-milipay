-- V49：FIN-02 结算派生需要按业务类型汇总分录。
ALTER TABLE `entry`
  ADD COLUMN `biz_type` VARCHAR(16) NULL DEFAULT NULL COMMENT '业务类型（PAY_IN/REFUND_OUT/SPLIT/ADJUST 等）' AFTER `account_code`,
  ADD KEY `idx_2` (`tenant_id`, `biz_type`, `occurred_at`);
