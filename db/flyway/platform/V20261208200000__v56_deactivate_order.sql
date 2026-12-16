-- V56（P0 B-01 / §5.5、§6.11.1、§6.13.2、§7.1.4、AUD-18）：主体停用作业链。
--
-- 四类主体（服务商 / 间连商户 / 直连商户 / 租户）共用同一条六步作业链，
-- 差异只在闸门严格度。原实现只有租户级 /v1/admin/govern/tenants/status，
-- 商户级停用"只能直接改库"，违反"禁止裸改 status"。
--
-- 「停用不等待清零，但必须有兜底」：作业单允许在途未清零，但每笔必须有归属人；
-- 强制终态申报必须双人复核。这两条是本表设计的核心，不是可选校验。

CREATE TABLE `deactivate_order` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `op_no` VARCHAR(64) NOT NULL COMMENT '作业单号',
  `subject_type` VARCHAR(24) NOT NULL COMMENT 'SP / MCH / DM / TENANT',
  `deactivate_type` VARCHAR(16) NOT NULL COMMENT 'SUSPEND 停用 / CLEAR 清退 / CANCEL 注销',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '主体租户',
  `subject_no` VARCHAR(32) NOT NULL COMMENT '主体编号（sp_no / mch_no / tenant_id）',
  `stage` TINYINT NOT NULL DEFAULT 1 COMMENT '当前阶段 1–6（§5.5.1 固定顺序）',
  `status` VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT / IN_PROGRESS / PENDING_APPROVAL / APPROVED / REJECTED / COMPLETED / CANCELLED',
  `reason_code` VARCHAR(32) NOT NULL COMMENT '停用原因码',
  `reason` VARCHAR(256) NULL DEFAULT NULL COMMENT '原因说明',
  `submitter` VARCHAR(64) NOT NULL COMMENT '发起人',
  `approver` VARCHAR(64) NULL DEFAULT NULL COMMENT '审批人',
  `reviewer` VARCHAR(64) NULL DEFAULT NULL COMMENT '复核人（终态申报双人）',
  `applicant_role` VARCHAR(24) NOT NULL DEFAULT 'PLATFORM' COMMENT 'PLATFORM / RISK / COMPLIANCE / SELF 主体主动',
  `frozen_at` DATETIME(3) NULL DEFAULT NULL COMMENT '① 入口冻结时刻',
  `inflight_json` JSON NULL DEFAULT NULL COMMENT '② 在途清单快照（笔数/金额/账龄/归属人）',
  `inflight_owner_ok` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '② 是否每笔都有归属人',
  `declaration_json` JSON NULL DEFAULT NULL COMMENT '③ 强制终态申报（凭证号+审批单号）',
  `holder_json` JSON NULL DEFAULT NULL COMMENT '④ 义务承接岗位（退款/对账/结算/分润）',
  `report_json` JSON NULL DEFAULT NULL COMMENT '⑤ 报备去留（保留/撤销+期限）',
  `readonly_at` DATETIME(3) NULL DEFAULT NULL COMMENT '⑥ 只读生效时刻',
  `close_combine_required` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '直连停用必须先关合单（§7.1.4）',
  `combine_closed` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '合单是否已关闭',
  `settlement_cleared` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '退出清算是否完成（§5.5.8）',
  `approval_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '关联审批单号',
  `remark` VARCHAR(256) NULL DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`op_no`),
  KEY `idx_1` (`tenant_id`,`subject_type`,`subject_no`),
  KEY `idx_2` (`status`,`stage`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='四类主体停用作业单。六步固定顺序，禁止裸改 status（§5.5）。';

CREATE TABLE `deactivate_order_item` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `op_no` VARCHAR(64) NOT NULL COMMENT '作业单号',
  `tenant_id` VARCHAR(32) NOT NULL COMMENT '租户',
  `source_no` VARCHAR(32) NOT NULL COMMENT '号源',
  `channel_code` VARCHAR(16) NOT NULL COMMENT '渠道',
  `channel_mch_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '渠道侧子商户号',
  `sp_mch_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '渠道侧服务商号',
  `app_id` VARCHAR(64) NULL DEFAULT NULL COMMENT 'AppID',
  `inflight_count` INT NOT NULL DEFAULT 0 COMMENT '在途笔数',
  `inflight_amount` BIGINT NOT NULL DEFAULT 0 COMMENT '在途金额（分）',
  `unsettled_refund` BIGINT NOT NULL DEFAULT 0 COMMENT '未结退款（分）',
  `unsettled_split` BIGINT NOT NULL DEFAULT 0 COMMENT '未结分账（分）',
  `open_dispute` INT NOT NULL DEFAULT 0 COMMENT '未决拒付/投诉数',
  `report_decision` VARCHAR(16) NULL DEFAULT NULL COMMENT 'KEEP 保留 / REVOKE 撤销',
  `report_deadline` DATETIME(3) NULL DEFAULT NULL COMMENT '保留到期日',
  `report_revoke_at` DATETIME(3) NULL DEFAULT NULL COMMENT '撤销生效日',
  `holder` VARCHAR(64) NULL DEFAULT NULL COMMENT '承接人',
  `approver` VARCHAR(64) NULL DEFAULT NULL COMMENT '审批人',
  `approval_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '审批单号',
  `channel_receipt_no` VARCHAR(64) NULL DEFAULT NULL COMMENT '渠道侧回执号（撤销必填）',
  `remark` VARCHAR(256) NULL DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`tenant_id`,`op_no`,`source_no`),
  KEY `idx_1` (`op_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='停用作业逐号源清单：服务商停用不能只写"保留/撤销"一行（§5.5.4）。';
