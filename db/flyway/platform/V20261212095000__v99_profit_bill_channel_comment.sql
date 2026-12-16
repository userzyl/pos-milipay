-- V99（补 09 §11.4 计划 V78；实际编号 V99，37 号审计 §6.2-R2）：profit_bill.pay_channel 列注释迁移。
-- 仅注释变更，无类型/默认值/数据变更；列定义逐字对齐 db/ddl/platform.sql:1455
-- （`pay_channel` VARCHAR(16) NOT NULL），只替换 COMMENT。
-- 回滚：去掉注释（恢复为 'BALANCE / BANK'）：
--   ALTER TABLE `profit_bill` MODIFY COLUMN `pay_channel` VARCHAR(16) NOT NULL COMMENT 'BALANCE / BANK';
ALTER TABLE `profit_bill`
  MODIFY COLUMN `pay_channel` VARCHAR(16) NOT NULL
  COMMENT 'BANK / OFFSET（打款 / 抵扣）；存量 BALANCE 为冻结待处理';
