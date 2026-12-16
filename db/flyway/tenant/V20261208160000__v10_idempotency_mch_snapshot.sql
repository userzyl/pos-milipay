-- V10（P0 B-10 / §9.1 #5、§9.2）：tenant 库 idempotency_record 同步平台库口径。
--
-- 平台库 V52 已改 (tenant_id, mch_no, idempotency_key) 唯一并新增 request_snapshot_json；
-- tenant 库同名表结构必须一致，否则跨库迁移/对账脚本按列名取值会静默降级。

ALTER TABLE `idempotency_record`
  ADD COLUMN `mch_no` VARCHAR(32) NOT NULL DEFAULT '' COMMENT '商户号；退款/分账等无商户维度时为空串' AFTER `biz_type`,
  ADD COLUMN `request_snapshot_json` JSON NULL DEFAULT NULL COMMENT '首次请求快照（永不覆盖，重放返回它）' AFTER `request_hash`;

ALTER TABLE `idempotency_record`
  DROP INDEX `uk_1`;

ALTER TABLE `idempotency_record`
  ADD UNIQUE KEY `uk_1` (`tenant_id`,`mch_no`,`idempotency_key`);

UPDATE `idempotency_record`
   SET `request_snapshot_json` = `response_json`
 WHERE `request_snapshot_json` IS NULL;
