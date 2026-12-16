-- V21：N4-P1-4 退款未知态查单累计与转人工标记（25 T-REFUND-QUERY）
ALTER TABLE `refund_order`
    ADD COLUMN `query_count` SMALLINT NOT NULL DEFAULT 0 COMMENT '退款查单次数' AFTER `freeze_ref`,
    ADD COLUMN `last_query_at` DATETIME(3) NULL DEFAULT NULL COMMENT '最近退款查单时刻' AFTER `query_count`,
    ADD COLUMN `manual_required` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '未知超限转人工标记（保持冻结）' AFTER `last_query_at`;
