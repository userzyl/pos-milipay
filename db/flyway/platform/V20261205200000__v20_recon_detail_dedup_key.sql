-- V20：N3-P2-6 recon_detail channel-only 行防重
-- pay_no 可空，MySQL 唯一键对 NULL 不去重；改用非空 dedup_key（pay_no，缺失时 channel_trade_no）。
ALTER TABLE `recon_detail`
    ADD COLUMN `dedup_key` VARCHAR(64) NULL DEFAULT NULL COMMENT '业务幂等键：pay_no 或 channel_trade_no' AFTER `channel_trade_no`;

-- 历史行可能存在 pay_no 与 channel_trade_no 双 NULL：用主键生成兜底值，保证 MODIFY NOT NULL 可执行。
UPDATE `recon_detail`
SET `dedup_key` = CONCAT('DETAIL-', `id`)
WHERE `dedup_key` IS NULL AND `pay_no` IS NULL AND `channel_trade_no` IS NULL;

UPDATE `recon_detail`
SET `dedup_key` = COALESCE(`pay_no`, `channel_trade_no`)
WHERE `dedup_key` IS NULL;

ALTER TABLE `recon_detail`
    MODIFY `dedup_key` VARCHAR(64) NOT NULL COMMENT '业务幂等键：pay_no 或 channel_trade_no',
    DROP INDEX `uk_2`,
    ADD UNIQUE KEY `uk_2` (`settle_date`,`batch_no`,`dedup_key`);
