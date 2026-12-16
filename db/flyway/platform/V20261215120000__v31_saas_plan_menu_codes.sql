-- V31：套餐档位增加「菜单权限」范围（套餐可开放的菜单编码集合，逗号分隔）。
-- 背景：运营需要按套餐配置可开放的菜单权限范围（如基础套餐仅含部分菜单）。
-- 回滚：ALTER TABLE saas_plan DROP COLUMN menu_codes;

ALTER TABLE `saas_plan`
  ADD COLUMN `menu_codes` TEXT NULL COMMENT '套餐可使用的菜单编码集合（逗号分隔，空=不限制）' AFTER `feature_json`;
