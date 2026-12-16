-- V12：审计整改 P0（F-05 / F-07 / F-08）
-- 1) settle_order 增加 split_amount / penalty_and_arrears（17T §6 五项口径）；
--    adjust_amt 保留不删（用户明确不得擅自删列）。
-- 2) recon_summary 删除 uk_2(tenant_id)、uk_3(mch_no)：它们使同租户只能有一条汇总，
--    多商户/多批次汇总插入会冲突（26 T-63 只要求 uk_1(batch_no, tenant_id, mch_no)）。
-- 3) split_receiver 删除 uk_2(tenant_id)：使一个租户只能建一个分账接收方。

ALTER TABLE `settle_order`
    ADD COLUMN `split_amount` BIGINT NOT NULL DEFAULT 0 COMMENT '已分账出账额（分）' AFTER `refund_amt`,
    ADD COLUMN `penalty_and_arrears` BIGINT NOT NULL DEFAULT 0 COMMENT '罚没与抵扣（含欠费，分）' AFTER `split_amount`;

ALTER TABLE `recon_summary`
    DROP INDEX `uk_2`,
    DROP INDEX `uk_3`;

ALTER TABLE `split_receiver`
    DROP INDEX `uk_2`;
