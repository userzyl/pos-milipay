-- V23：租户档案补齐（对齐通用后台租户管理：租户名 / 联系人 / 联系手机 / 账号额度 / 套餐到期时间）。
-- 背景：原 tenant_lifecycle 只记录生命周期状态与套餐号，缺少租户管理页需要的档案字段。
-- 回滚：ALTER TABLE `tenant_lifecycle` DROP COLUMN ...（5 列）。

ALTER TABLE `tenant_lifecycle`
  ADD COLUMN `tenant_name` VARCHAR(128) NULL DEFAULT NULL COMMENT '租户名称' AFTER `tenant_id`,
  ADD COLUMN `contact_name` VARCHAR(64) NULL DEFAULT NULL COMMENT '联系人' AFTER `tenant_type`,
  ADD COLUMN `contact_mobile` VARCHAR(32) NULL DEFAULT NULL COMMENT '联系手机' AFTER `contact_name`,
  ADD COLUMN `account_count` INT NULL DEFAULT NULL COMMENT '账号额度' AFTER `contact_mobile`,
  ADD COLUMN `expire_at` DATETIME(3) NULL DEFAULT NULL COMMENT '套餐到期时间' AFTER `trial_end_at`;
