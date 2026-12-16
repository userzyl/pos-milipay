-- V46：V-15 退款基数修复配套——历史成功单回填实付金额。
-- 依据 03 R8.5-1：退款基数应为实付金额（paid_amount），此前支付成功只写 paid_at，
-- paid_amount 恒为 NULL，RefundServiceImpl 退回使用下单金额 amount。
-- 只回填已成功/已退款状态的存量数据；不做表结构变更，可重复执行（IS NULL 幂等）。
UPDATE `pay_order`
SET `paid_amount` = `amount`
WHERE `paid_amount` IS NULL
  AND `status` IN ('SUCCESS', 'PARTIAL_REFUNDED', 'REFUNDED');
