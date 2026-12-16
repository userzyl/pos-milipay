-- V101（S07 P1-16）：划付退票转人工处置标志（不新增状态值，裁决 2）。
--
-- 退票处置口径：单据置 REJECTED（复用失败流程）+ failure_type=RETURNED（V93 保留）；
-- manual_required=1 表示冻结资金保留待人工处置（重新划付或线下处理），
-- 配合治理域告警 PAYOUT_RETURNED_MANUAL 驱动财务处理。
--
-- 回滚：
--   ALTER TABLE payout_order DROP COLUMN manual_required;

ALTER TABLE `payout_order`
  ADD COLUMN `manual_required` TINYINT(1) NOT NULL DEFAULT 0
      COMMENT '转人工处置标志：0=否，1=退票待人工处理' AFTER `failure_type`;
