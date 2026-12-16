-- V58（P1 / B-13 / B-15 / B-14 / §3.11.2、§3.11.5、§3.11.6）：账号生命周期、密码与 MFA、开通补偿。
--
-- 现状缺口：
--   1. sys_user 只有 status ACTIVE/DISABLED，没有锁定原因、锁定到期、失败计数 →
--      "连续 5 次锁 15 分钟 / 10 次锁至人工"无处落地（§3.11.5）。
--   2. 没有密码历史 → "不得与最近 3 次相同"（§3.11.5）无法校验。
--   3. 没有 MFA 字段 → "平台岗强制 TOTP"（§3.11.5）无法落地。
--   4. 没有按「账号 + IP」双维度的失败计数 → 单 IP 爆破与多 IP 撞库都拦不住。
--   5. 没有开通补偿表 → 跨库（platform/tenant）开通做不到真原子，
--      只能留 PROVISIONING 中间态并靠它重试（§3.11.6、验收要点 7）。
--
-- 三条纪律体现在表结构里：
--   1. 账号不可删除 → 不建 delete 路径，只加状态与锁定字段；
--   2. 停用必须升 token_version → 字段已在，应用层强制 +1；
--   3. 交接完成才允许停用 → handover_to/handover_at 由交接动作写入。

ALTER TABLE `sys_user`
  ADD COLUMN `mobile_verified_at` DATETIME(3) NULL DEFAULT NULL COMMENT '手机号最近验证时刻（变更/启用需重新验证）' AFTER `mobile_hash`,
  ADD COLUMN `lock_reason` VARCHAR(16) NULL DEFAULT NULL COMMENT '锁定原因：FAIL_COUNT 失败次数 / RISK 风控 / MANUAL 人工' AFTER `status`,
  ADD COLUMN `locked_until` DATETIME(3) NULL DEFAULT NULL COMMENT '自动解锁时刻；NULL 且 lock_reason 非空 = 锁至人工解锁' AFTER `lock_reason`,
  ADD COLUMN `fail_count` INT NOT NULL DEFAULT 0 COMMENT '连续失败次数（账号维度）' AFTER `locked_until`,
  ADD COLUMN `mfa_secret` VARCHAR(128) NULL DEFAULT NULL COMMENT 'TOTP 密钥密文' AFTER `fail_count`,
  ADD COLUMN `mfa_enabled` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已开启 MFA' AFTER `mfa_secret`,
  ADD COLUMN `handover_to` VARCHAR(32) NULL DEFAULT NULL COMMENT '离职交接接手人 user_no' AFTER `mfa_enabled`,
  ADD COLUMN `handover_at` DATETIME(3) NULL DEFAULT NULL COMMENT '交接完成时刻' AFTER `handover_to`,
  ADD COLUMN `disabled_reason` VARCHAR(256) NULL DEFAULT NULL COMMENT '停用原因（§3.11.2 必填）' AFTER `handover_at`,
  ADD COLUMN `disabled_at` DATETIME(3) NULL DEFAULT NULL COMMENT '停用时刻（用于"连续停用 > 90 天需复核"）' AFTER `disabled_reason`;

-- 密码历史：保留最近 N 条用于"不得与最近 3 次相同"。只增不改，按 user_no 倒序取。
CREATE TABLE `password_history` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '所属主体；平台账号为 0',
  `user_no` VARCHAR(32) NOT NULL COMMENT '账号标识',
  `password_hash` VARCHAR(128) NOT NULL COMMENT '当次设置的密码哈希（不落明文）',
  `set_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '操作人；本人改密时等于 user_no',
  `reason` VARCHAR(16) NOT NULL DEFAULT 'CHANGE' COMMENT 'CHANGE 本人改密 / RESET 管理员重置 / INIT 初始密码',
  PRIMARY KEY (`id`),
  KEY `idx_1` (`user_no`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='密码历史（§3.11.5 不得与最近 3 次相同）。只增不改。';

-- 失败计数：按「账号 + IP」双维度（§3.11.5），取两者较严。
CREATE TABLE `login_fail_counter` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `tenant_id` VARCHAR(32) NOT NULL DEFAULT '0' COMMENT '所属主体',
  `user_no` VARCHAR(32) NOT NULL COMMENT '账号标识',
  `ip` VARCHAR(45) NOT NULL COMMENT '来源 IP；账号维度计数写 * 占位行',
  `fail_count` INT NOT NULL DEFAULT 0 COMMENT '该维度连续失败次数',
  `last_fail_at` DATETIME(3) NULL DEFAULT NULL COMMENT '最近失败时刻',
  `locked_until` DATETIME(3) NULL DEFAULT NULL COMMENT '该维度触发的锁定到期',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`user_no`,`ip`),
  KEY `idx_1` (`ip`,`last_fail_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='登录失败计数（账号+IP 双维度）。account 维度用 ip=* 一行，IP 维度用 user_no=* 一行。';

-- 开通补偿：跨库开通不能真原子，用可观测中间态 + 幂等重试替代伪事务（§3.11.6）。
CREATE TABLE `provision_retry` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `business_key` VARCHAR(96) NOT NULL COMMENT '幂等键：场景:主体类型:主体编号（如 OPEN:SP:SP001）',
  `scene` VARCHAR(24) NOT NULL COMMENT 'TENANT_OPEN / SP_OPEN / MCH_APPLY / DIRECT_OPEN',
  `owner_type` VARCHAR(16) NOT NULL COMMENT 'SP / MCH / DIRECT',
  `owner_no` VARCHAR(32) NOT NULL COMMENT '主体编号',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '主体所属租户',
  `admin_user_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '已建管理员账号（未建为空）',
  `admin_login` VARCHAR(64) NULL DEFAULT NULL COMMENT '管理员登录名（重试补齐时复用，幂等）',
  `step_reached` VARCHAR(32) NOT NULL DEFAULT 'OWNER' COMMENT 'OWNER/ACCOUNT/ROLE/SCOPE/TOKEN 已完成的最后一步',
  `status` VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / RETRYING / DONE / FAILED',
  `retry_count` INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
  `last_error` VARCHAR(512) NULL DEFAULT NULL COMMENT '最近一次失败原因',
  `next_retry_at` DATETIME(3) NULL DEFAULT NULL COMMENT '下次重试时刻（指数退避）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`business_key`),
  KEY `idx_1` (`status`,`next_retry_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='开通补偿重试（§3.11.6 验收要点 7：重试不产生半个租户）。';
