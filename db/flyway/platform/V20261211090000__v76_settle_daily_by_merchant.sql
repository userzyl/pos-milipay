-- V76（F05 / 裁决 13）：结算按商户维度 + 日账期。
-- 1) entry 增加 mch_no；只回填能确定商户的两类分录，其余归 PLATFORM_UNASSIGNED。
-- 2) settle_order 增加 mch_no，防重键改为 (tenant_id, mch_no, period, cycle)。

ALTER TABLE `entry`
  ADD COLUMN `mch_no` VARCHAR(32) NOT NULL DEFAULT 'PLATFORM_UNASSIGNED'
    COMMENT '商户号；无法关联归 PLATFORM_UNASSIGNED' AFTER `tenant_id`;

CREATE INDEX `idx_entry_mch` ON `entry` (`tenant_id`, `mch_no`, `biz_type`, `occurred_at`);

-- 支付入账：ref_no = pay_no
UPDATE `entry` e
  JOIN `pay_order` p ON p.`pay_no` = e.`ref_no`
SET e.`mch_no` = p.`mch_no`
WHERE e.`biz_type` = 'PAY_IN'
  AND e.`mch_no` = 'PLATFORM_UNASSIGNED';

-- 退款出账：ref_no = refund_no → pay_order
UPDATE `entry` e
  JOIN `refund_order` r ON r.`refund_no` = e.`ref_no`
  JOIN `pay_order` p ON p.`pay_no` = r.`pay_no`
SET e.`mch_no` = p.`mch_no`
WHERE e.`biz_type` = 'REFUND_OUT'
  AND e.`mch_no` = 'PLATFORM_UNASSIGNED';

ALTER TABLE `settle_order`
  ADD COLUMN `mch_no` VARCHAR(32) NOT NULL DEFAULT ''
    COMMENT '商户号；存量按 tenant_id 回填' AFTER `tenant_id`;

UPDATE `settle_order` SET `mch_no` = `tenant_id` WHERE `mch_no` = '';

ALTER TABLE `settle_order`
  DROP INDEX `uk_1`,
  ADD UNIQUE KEY `uk_1` (`tenant_id`, `mch_no`, `period`, `cycle`);
