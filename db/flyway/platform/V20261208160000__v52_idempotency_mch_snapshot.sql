-- V52（P0 B-10 / §9.1 #5、§9.2）：支付幂等首次快照 + 幂等键含商户维度。
--
-- 两个缺陷：
--   1. 幂等键只按 (tenant_id, idempotency_key) 唯一。同一服务商下两个商户
--      用相同 out_trade_no 会互相命中，返回别人的订单。
--   2. 渠道回写后用 updateIdempotentResponse() 覆盖 response_json，
--      商户重放时拿到的是"最新状态"而不是"首次结果快照"，
--      按本地状态机重放会重复发货。
--
-- 修复：
--   - 唯一键改为 (tenant_id, mch_no, idempotency_key)，mch_no 为 '' 的历史行
--     （退款/分账等无商户维度的业务）保持向后兼容。
--   - 新增 request_snapshot_json：首次请求快照，永不覆盖。
--   - response_json 语义收窄为"最新状态"，仅供查询与对账，不用于重放。

ALTER TABLE `idempotency_record`
  ADD COLUMN `mch_no` VARCHAR(32) NOT NULL DEFAULT '' COMMENT '商户号；退款/分账等无商户维度时为空串' AFTER `biz_type`,
  ADD COLUMN `request_snapshot_json` JSON NULL DEFAULT NULL COMMENT '首次请求快照（永不覆盖，重放返回它）' AFTER `request_hash`;

ALTER TABLE `idempotency_record`
  DROP INDEX `uk_1`;

ALTER TABLE `idempotency_record`
  ADD UNIQUE KEY `uk_1` (`tenant_id`,`mch_no`,`idempotency_key`);

-- 历史行回填商户维度：能对上支付单的取 pay_order.mch_no，对不上的保持空串。
UPDATE `idempotency_record` i
  JOIN `pay_order` o
    ON o.tenant_id = i.tenant_id
   AND o.out_trade_no = i.idempotency_key
   AND i.biz_type = 'PAY'
   SET i.mch_no = o.mch_no
 WHERE i.mch_no = '';

-- 首次请求快照对历史行用现有 response_json 兜底，保证重放路径不返回 null。
UPDATE `idempotency_record`
   SET `request_snapshot_json` = `response_json`
 WHERE `request_snapshot_json` IS NULL;
