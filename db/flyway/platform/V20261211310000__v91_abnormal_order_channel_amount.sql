-- V91（F04 / 裁决 9）：异常单渠道实收金额、放开同一支付单多池、启用 T-20。
--
-- 回滚：
--   ALTER TABLE abnormal_order DROP COLUMN channel_amount, ADD UNIQUE KEY uk_2 (pay_no);
--   UPDATE job_definition SET status='DISABLED' WHERE job_code='T-20';

ALTER TABLE `abnormal_order`
  ADD COLUMN `channel_amount` BIGINT NULL DEFAULT NULL
      COMMENT '渠道实收金额（分）；失败×成功补入账用' AFTER `query_count`;

ALTER TABLE `abnormal_order`
  DROP INDEX `uk_2`,
  ADD KEY `idx_3` (`pay_no`);

UPDATE `job_definition`
   SET `status` = 'ENABLED',
       `remark` = 'F04 失败×成功退款（先补记渠道入账再退款）'
 WHERE `job_code` = 'T-20';
