-- V74（F02 / 裁决 2）：分账回退结果未知时用标记列表达"回退中"，不新增 status 取值。
--
-- 存量行默认 0；渠道回退查询接口（W17）在 S11 实现后由 pollReversePending 清理。

ALTER TABLE `split_order`
  ADD COLUMN `reverse_pending` TINYINT(1) NOT NULL DEFAULT 0
      COMMENT '回退中：1=渠道结果未知/处理中，status 不变' AFTER `reversed_ref`,
  ADD COLUMN `reverse_channel_status` VARCHAR(16) NULL DEFAULT NULL
      COMMENT '最近一次渠道回退状态：SUCCESS/FAILED/UNKNOWN/PROCESSING' AFTER `reverse_pending`,
  ADD COLUMN `reverse_attempts` INT NOT NULL DEFAULT 0
      COMMENT '回退尝试次数' AFTER `reverse_channel_status`,
  ADD KEY `idx_3` (`tenant_id`, `reverse_pending`);
