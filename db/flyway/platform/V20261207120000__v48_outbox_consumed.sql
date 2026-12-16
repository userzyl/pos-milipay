-- V48：outbox 增加下游消费位标（账务 PAY_SUCCESS 消费、退款入账等）。
-- 背景：FIN-01/FIN-02 需要“上游事务已提交”的可靠信号；仅靠投递状态无法区分
-- 通知是否已发与账务是否已落，故新增 consumed_at / consumer 独立记录消费进度。

ALTER TABLE `outbox_message`
  ADD COLUMN `consumed_at` DATETIME(3) NULL DEFAULT NULL COMMENT '下游消费完成时刻 UTC；为空表示未消费' AFTER `last_error`,
  ADD COLUMN `consumer` VARCHAR(64) NULL DEFAULT NULL COMMENT '消费者标识（如 settle-pay-in）' AFTER `consumed_at`,
  ADD KEY `idx_3` (`event_type`, `consumed_at`);
