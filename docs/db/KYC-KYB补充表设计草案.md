# KYC/KYB 补充表设计草案（待评审，不落库）

> 依据：01/07-3 §3.1.1 四项必做（受益所有人、制裁/PEP、经营范围类目、风险初评）+ 三条纪律（留档、不降级、定期复评）。
> 状态：**草案**。未生成 Flyway，不落正式库；评审通过后追加 V12+。

## 1. 缺口

26 号 132 表没有 KYC/KYB 尽调表；仅靠 `mch_profile.risk_level` 无法记录受益所有人、筛查命中、依据材料与复核时限。

## 2. 建议新增（A 类，tenant 库，均带 `tenant_id`）

### 2.1 `kyc_case`（尽调主单）
| 列 | 类型 | 约束 | 说明 |
|---|---|---|---|
| `case_no` | VARCHAR(32) | NOT NULL | 尽调单号 |
| `tenant_id` | VARCHAR(32) | NOT NULL | 租户 |
| `mch_no` | VARCHAR(32) | NULL | 商户号 |
| `apply_no` | VARCHAR(32) | NULL | 进件单引用 |
| `subject_type` | VARCHAR(16) | NOT NULL | COMPANY/INDIVIDUAL |
| `case_type` | VARCHAR(8) | NOT NULL | KYC/KYB |
| `status` | VARCHAR(16) | NOT NULL | DRAFT/SCREENING/REVIEWING/PASSED/REJECTED/EXPIRED |
| `risk_level` | VARCHAR(8) | NOT NULL | LOW/MID/HIGH（初评） |
| `reviewed_by` | VARCHAR(64) | NULL | 尽调人 |
| `reviewed_at` | DATETIME(3) | NULL | 结论时刻 |
| `next_review_at` | DATETIME(3) | NULL | 6/12/24 个月复评 |
| `conclusion` | VARCHAR(512) | NULL | 结论/依据摘要 |
| `exception_approval_no` | VARCHAR(64) | NULL | 例外审批单（不得静默放行） |

唯一键 `(tenant_id, case_no)`；索引 `(tenant_id, mch_no, status)`、`(next_review_at)`。

### 2.2 `kyc_beneficial_owner`（受益所有人）
| 列 | 类型 | 说明 |
|---|---|---|
| `tenant_id` | VARCHAR(32) | 租户 |
| `case_no` | VARCHAR(32) | 尽调单 |
| `owner_name_cipher` | VARCHAR(256) | 姓名密文 |
| `owner_id_hash` | CHAR(64) | 证件号哈希 |
| `holding_ratio_bp` | INT | 持股比例（bp） |
| `control_type` | VARCHAR(16) | SHAREHOLDING/ACTUAL_CONTROL/NONE |
| `screening_status` | VARCHAR(16) | CLEAR/HIT/MANUAL |
| `evidence_ref` | VARCHAR(128) | 依据材料 |
| `no_ubo_reason` | VARCHAR(256) | 无实际控制人说明 |

唯一键 `(tenant_id, case_no, owner_id_hash)`。

### 2.3 `kyc_screening_hit`（制裁/PEP 命中）
| 列 | 类型 | 说明 |
|---|---|---|
| `tenant_id` | VARCHAR(32) | 租户 |
| `case_no` | VARCHAR(32) | 尽调单 |
| `target_type` | VARCHAR(16) | SUBJECT/LEGAL_PERSON/UBO |
| `target_name_cipher` | VARCHAR(256) | 命中对象密文 |
| `list_type` | VARCHAR(16) | SANCTION/PEP |
| `matched_score` | DECIMAL(5,4) | 匹配度 |
| `decision` | VARCHAR(16) | CLEAR/HIT/MANUAL |
| `decided_by` | VARCHAR(64) | 人工判定人 |
| `evidence_ref` | VARCHAR(128) | 留档 |

索引 `(tenant_id, case_no)`、`(decision)`。

### 2.4 `kyc_risk_factor`（初评因子快照）
| 列 | 类型 | 说明 |
|---|---|---|
| `tenant_id` | VARCHAR(32) | 租户 |
| `case_no` | VARCHAR(32) | 尽调单 |
| `factor_code` | VARCHAR(32) | CATEGORY/SUBJECT_TYPE/AGE/LOCATION/ACCOUNT/LEGAL_PERSON_COUNT/SCENE |
| `factor_value` | VARCHAR(128) | 原值 |
| `score` | INT | 因子分 |
| `weight_version` | VARCHAR(16) | 评分口径版本 |

唯一键 `(tenant_id, case_no, factor_code)`。

## 3. 评审问题

1. 表名/字段是否符合 26 号命名与通用列（id/version/created_at/updated_by/trace_id）约定？
2. 受益所有人证件号用哈希是否满足反洗钱留存要求，是否还需加密原值？
3. 复评周期由 `next_review_at` 驱动还是任务表 T-34 生成？
4. 例外审批是否复用 `approval_order`，还是尽调单内字段？
5. 数据分级：受益所有人姓名/证件号应标记 L1，需同步 `data_classification`。

## 4. 处理

- **不生成 DDL、不落库**；评审通过后追加 V12+ 并更新 26 号文档与 132 表基线。
