-- V60（P1 / B-20 / §5.5.9 第 1709–1718 行）：商户转签与服务商退出承接。
--
-- 转签不是迁移（第 1711 行）：必须换服务商、重新进件生成新子商户号，不得复用原号源。
-- 六条规则里有一条文档自己标了"待业务确认"（第 4 条在途归属），
-- 所以本表把 in_flight_owner / in_flight_note 做成可空 + 备注，
-- 而不是加一条"必须归原服务商"的硬约束——那等于替业务拍板。

CREATE TABLE `tenant_signover` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `signover_no` VARCHAR(64) NOT NULL COMMENT '转签单号',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '原租户',
  `mch_no` VARCHAR(32) NOT NULL COMMENT '商户号',
  `origin_sp_no` VARCHAR(32) NOT NULL COMMENT '原服务商号',
  `new_sp_no` VARCHAR(32) NOT NULL COMMENT '新服务商号（必须不同，第 5 条禁止原地改归属）',
  `new_source_no` VARCHAR(32) NOT NULL COMMENT '新号源号（不得复用原号源，第 2 条）',
  `new_sub_mch_no` VARCHAR(64) NOT NULL COMMENT '新子商户号（不得复用原子商户号，第 2 条）',
  `origin_confirmed` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '原服务商书面确认',
  `origin_reject_note` VARCHAR(256) NULL DEFAULT NULL COMMENT '原服务商拒绝理由（拒绝必填，进争议流程）',
  `merchant_confirmed` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '商户书面确认',
  `new_sp_confirmed` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '新服务商书面确认',
  `forced` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '1=强制转签（原主体注销/失联，第 6 条）',
  `in_flight_owner` VARCHAR(64) NULL DEFAULT NULL COMMENT '在途归属约定（第 4 条待业务确认，允许空）',
  `in_flight_note` VARCHAR(256) NULL DEFAULT NULL COMMENT '在途归属备注（写明来源条款与待确认状态）',
  `gate_snapshot_json` JSON NULL DEFAULT NULL COMMENT '六闸判定快照（§5.5.6，可复核）',
  `history_frozen_at` DATETIME(3) NULL DEFAULT NULL COMMENT '历史归属快照冻结时刻（第 3 条历史不变）',
  `status` VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT / CONFIRMING / APPROVED / COMPLETED / REJECTED / CANCELLED',
  `effective_at` DATETIME(3) NULL DEFAULT NULL COMMENT '转签生效时刻',
  `approval_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '审批单号',
  `remark` VARCHAR(256) NULL DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`signover_no`),
  UNIQUE KEY `uk_2` (`tenant_id`,`mch_no`,`status`,`origin_sp_no`),
  KEY `idx_1` (`origin_sp_no`,`status`),
  KEY `idx_2` (`new_sp_no`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户转签单。六条规则见 §5.5.9；第 4 条在途归属文档标注待业务确认。';
