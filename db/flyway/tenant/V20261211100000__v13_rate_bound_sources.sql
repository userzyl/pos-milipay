-- v13（F06）：费率边界来源。
-- sp_contract.max_rate_bp = 合同最高商户费率；rate_version 三列 = 生效时点成本/分润/平台留存留痕。

ALTER TABLE `sp_contract`
  ADD COLUMN `max_rate_bp` INT NULL DEFAULT NULL COMMENT '合同最高商户费率（基点）';

ALTER TABLE `rate_version`
  ADD COLUMN `cost_bp_snapshot` INT NULL DEFAULT NULL COMMENT '成本费率快照（bp）',
  ADD COLUMN `sp_profit_bp_snapshot` INT NULL DEFAULT NULL COMMENT '服务商分润快照（bp）',
  ADD COLUMN `platform_retain_bp_snapshot` INT NULL DEFAULT NULL COMMENT '平台留存快照（bp）';
