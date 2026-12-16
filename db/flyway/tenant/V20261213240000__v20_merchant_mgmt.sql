-- =====================================================================
-- v20 商户管理补全（需求 §5.7 / §6.11–§6.13 / §7.1）
--
-- 逻辑库说明（本文件是唯一新增迁移，按现有目录落在 platform 目录）：
--   * mch_profile / merchant_qualification / deactivate_order / qr_code /
--     agent_profit_rule 均属「租户业务库」（tenant 逻辑库）；
--   * 本文件只做「加列 / 建表」，不修改任何历史迁移，不删除数据。
--   * 所有新列可空或带默认值，存量数据无需回填即可启动。
-- =====================================================================

-- ① §6.11.1 通用编辑字段：mch_profile 原先没有联系人/电话/地址/营业时间/备注列，
--    商户端与平台端通用编辑只能改 mch_name/category_code（那是主体信息，必须走变更单）。
ALTER TABLE `mch_profile`
    ADD COLUMN `contact_name` VARCHAR(64) NULL DEFAULT NULL COMMENT '联系人（§6.11.1 通用编辑）' AFTER `category_code`,
    ADD COLUMN `contact_phone` VARCHAR(32) NULL DEFAULT NULL COMMENT '联系电话（脱敏展示）' AFTER `contact_name`,
    ADD COLUMN `address` VARCHAR(256) NULL DEFAULT NULL COMMENT '经营地址' AFTER `contact_phone`,
    ADD COLUMN `business_hours` VARCHAR(64) NULL DEFAULT NULL COMMENT '经营时间' AFTER `address`,
    ADD COLUMN `remark` VARCHAR(512) NULL DEFAULT NULL COMMENT '备注' AFTER `business_hours`;

-- ② §6.12 资质台账：年检提醒周期、渠道侧资质状态（一致性告警用）
ALTER TABLE `merchant_qualification`
    ADD COLUMN `annual_check` VARCHAR(16) NOT NULL DEFAULT 'NOT_REQUIRED' COMMENT 'PASSED/PENDING/OVERDUE/NOT_REQUIRED' AFTER `status`,
    ADD COLUMN `annual_check_due` DATETIME(3) NULL DEFAULT NULL COMMENT '年检到期日（按类型配置提醒周期）' AFTER `annual_check`,
    ADD COLUMN `channel_status` VARCHAR(16) NULL DEFAULT NULL COMMENT '渠道侧资质状态（APPROVED/REJECTED/PENDING）' AFTER `annual_check_due`,
    ADD COLUMN `channel_sync_at` DATETIME(3) NULL DEFAULT NULL COMMENT '渠道状态回写时刻' AFTER `channel_status`;

-- ③ §6.13.2 停用申请必填项与撤回：附件/拟生效时间/通知方式/撤回时间/申请类型
ALTER TABLE `deactivate_order`
    ADD COLUMN `apply_type` VARCHAR(16) NOT NULL DEFAULT 'SUSPEND' COMMENT 'SUSPEND / RESTORE' AFTER `deactivate_type`,
    ADD COLUMN `attachments` VARCHAR(1024) NULL DEFAULT NULL COMMENT '事实依据附件（逗号分隔对象存储引用）' AFTER `reason`,
    ADD COLUMN `planned_effective_at` DATETIME(3) NULL DEFAULT NULL COMMENT '拟生效时间' AFTER `attachments`,
    ADD COLUMN `notify_method` VARCHAR(32) NULL DEFAULT NULL COMMENT '通知方式（站内信/短信/邮件）' AFTER `planned_effective_at`,
    ADD COLUMN `withdrawn_at` DATETIME(3) NULL DEFAULT NULL COMMENT '撤回时刻（审批通过前可撤回）' AFTER `notify_method`;

-- ④ §6.8 收款码：金额模式、终端绑定、近 30 天扫码次数
ALTER TABLE `qr_code`
    ADD COLUMN `amount_mode` VARCHAR(16) NOT NULL DEFAULT 'FIXED_OPEN' COMMENT 'FIXED_OPEN 顾客输入 / INPUT_AMOUNT 收银员输入' AFTER `qr_type`,
    ADD COLUMN `terminal_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '终端码绑定的终端编号' AFTER `amount_mode`,
    ADD COLUMN `scan_count_30d` INT NOT NULL DEFAULT 0 COMMENT '近 30 天扫码次数（展示用）' AFTER `status`;

-- ⑤ §5.7.4 代理分润链（挂公司层，不挂号源层）
--    profit_rule 无 agent_no 列，代理比例需要独立台账；逐级递减 + 合计 ≤ 服务商应得
--    在保存时校验（保存即拒，不是保存后再扣减）。
CREATE TABLE IF NOT EXISTS `agent_profit_rule` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
    `updated_by` VARCHAR(64) NULL COMMENT '最后修改人',
    `trace_id` VARCHAR(64) NULL COMMENT '链路追踪',
    `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户（服务商租户）',
    `sp_no` VARCHAR(32) NOT NULL COMMENT '服务商',
    `agent_no` VARCHAR(32) NOT NULL COMMENT '代理 / 推广员编号',
    `agent_name` VARCHAR(128) NULL DEFAULT NULL COMMENT '代理名称（展示快照）',
    `level` TINYINT NOT NULL COMMENT '2 / 3（第 4 级提交即拒绝）',
    `parent_agent_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '上级代理；空表示上级为服务商',
    `kind` VARCHAR(16) NOT NULL DEFAULT 'AGENT' COMMENT 'AGENT / PROMOTER（推广员不进比率链）',
    `profit_bp` INT NOT NULL COMMENT '分润比例（万分比整数）',
    `reward_rule` VARCHAR(128) NULL DEFAULT NULL COMMENT '推广员计酬规则（不进比率链）',
    `rule_version` VARCHAR(32) NOT NULL COMMENT '业务版本号（新版本不覆盖旧版）',
    `effective_from` DATETIME(3) NOT NULL COMMENT '生效时间',
    `status` VARCHAR(16) NOT NULL DEFAULT 'EFFECTIVE' COMMENT 'EFFECTIVE / EXPIRED',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_agent_profit` (`tenant_id`, `sp_no`, `agent_no`, `rule_version`),
    KEY `idx_agent_profit_sp` (`tenant_id`, `sp_no`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='代理分润链（§5.7.4）：挂公司层，逐级递减 + 合计 ≤ 服务商应得，保存即校验';
