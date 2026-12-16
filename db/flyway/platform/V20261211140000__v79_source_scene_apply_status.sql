-- V79（F14）：场景开通以渠道回执为唯一依据。
--
-- 存量 opened=1 的行（历史可能没有回执号）保留已开通语义，统一置 OPENED，
-- 由运营按清单核对回执；新建/变更场景必须带回执号才能置 opened=1。

ALTER TABLE `source_scene`
  ADD COLUMN `apply_status` VARCHAR(8) NOT NULL DEFAULT 'NONE'
      COMMENT '开通状态：NONE/PENDING/OPENED（以渠道回执为唯一依据）' AFTER `opened`;

UPDATE `source_scene` SET `apply_status` = 'OPENED' WHERE `opened` = 1;

-- 回滚：
-- ALTER TABLE `source_scene` DROP COLUMN `apply_status`;
