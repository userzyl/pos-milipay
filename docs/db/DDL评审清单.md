# 132 表 DDL 与 Flyway V1–V7 评审清单

> 状态：**评审通过；staging 已落库，正式库待另签**。staging = 127.0.0.1:3306；正式库未执行。
> 授权：用户 2026-12-04 决定 Q-01，授权按 02/26 + 02/27 逐表生成。
> 生成脚本：`scripts/db/gen-ddl.mjs`（可重复执行，输出确定性 SQL）。

## 1. 交付物

| 文件 | 用途 |
|---|---|
| `db/ddl/platform.sql`、`tenant.sql`、`summary.sql` | 合并版 DDL，便于逐表评审 |
| `db/flyway/{platform,tenant,summary,archive,sandbox}/V*.sql` | Flyway V1–V7 批次脚本 |
| `db/ddl/inventory.json` | 132 张逻辑表的 T 编号、库、类、批次、列/键/索引/分区 |
| `db/ddl/132表清单.csv` | 评审用表格（T 编号、表名、库、类、批次、列数、键数、索引数、分区列） |
| `db/ddl/report.json` | 生成报告：物理表计数、批次明细、告警 |
| `db/ddl/verify.sql` + `docs/evidence/phase1/ddl-verification.txt` | P0/P1 验证 SQL 与实测输出 |

## 2. 覆盖口径

- **逻辑表 132 张**（与 §3 清单、附录 A 对齐）。
- **物理表 144 张**：`platform` 97 + `tenant` 42 + `summary` 5。差额 12 张来自 02/26 §2.1 的 `P/T` 同构表（base/身份/工单/导出等在平台与租户各一份）。
- `archive`、`sandbox` 本期无业务表，仅执行占位迁移并建立各自 `flyway_schema_history`。
- `pay-notify` 无自有表；`coupon/points_ledger/stored_value` 为 P2 预留，未建。

### 2.1 Flyway 批次

| 批次 | 版本 | 表范围 | 平台 | 租户 | 汇总 |
|---|---|---|---:|---:|---:|
| V1 | 20261204100100 | T-01～T-21A 基础与身份 | 22 | 10 | — |
| V2 | 20261204100200 | T-22～T-35、T-37 渠道/路由 | 15 | — | — |
| V3 | 20261204100300 | T-67～T-83、T-122～125、T-128 商户 | — | 22 | — |
| V4 | 20261204100400 | T-36、T-38～T-46、T-93/94 交易/逆向/通知 | 10 | 2 | — |
| V5 | 20261204100500 | T-47～T-66 资金/对账 | 20 | — | — |
| V6 | 20261204100600 | T-84～T-116（除 93/94）、T-126/127、T-129～131 | 30 | 8 | — |
| V7 | 20261204100700 | T-117～T-121 报表 | — | — | 5 |

合计 97 + 42 + 5 = 144 物理表；去重后 132 张逻辑表。

## 3. 26 号 P0 关闭情况（本地验证）

| P0 | 修复 | 验证结果 |
|---|---|---|
| P0-1 | `pay_order`、`account_flow`、`recon_detail`、`api_log`、`rpt_trade_daily` 主键含分区键 | `pay_order(id,created_at)`、`account_flow(id,created_at)`、`recon_detail(id,settle_date)`、`api_log(id,requested_at)`、`rpt_trade_daily(id,stat_date)`；建表无 `ERROR 1503` |
| P0-2 | `account_flow` 唯一键含 `created_at` | `uk_1(tenant_id,flow_no,created_at)` |
| P0-3 | `recon_detail` 补分区列 `settle_date` 与唯一键 | `settle_date DATE NOT NULL`；`uk_1(tenant_id,settle_date,detail_no)` |
| P0-4 | `chargeback_case`、`purge_progress` 索引引用 `status` | 两表均补 `status VARCHAR(16)`；索引 `(tenant_id,status,created_at)` / `(tenant_id,status)` 有效 |
| P0-5 | `sp_contract.version`、`profit_rule.version` 与乐观锁冲突 | 业务列改为 `contract_version` / `rule_version`，`version INT` 保留为乐观锁；唯一键同步改名 |

## 4. 26 号 P1 重点处理

| P1 | 处理 |
|---|---|
| `recon_diff.owner` NOT NULL 阻断 C6 | 改为可空（`IS_NULLABLE=YES`） |
| `sms_code` 无 `tenant_id` | 补 `tenant_id VARCHAR(32) NOT NULL`；唯一键 `(tenant_id,mobile_hash,scene,created_at)` |
| `webhook_delivery.delivery_no` 无唯一键 | 补 `uk_1(tenant_id,delivery_no)` |
| `settlement_account` 缺盲索引 | 补 `account_no_hash CHAR(64)` 与 `idx(tenant_id,account_no_hash)` |
| 索引数 >5 | 保留核心键并登记 5 张表：`pay_order(7)`、`recon_detail(6)`、`recon_diff(6)`、`cashier_session(7)`、`saas_entitlement(6)`；需 P1 收敛评审决定删/并 |
| `sp_profile.license_no` 明文 | DDL 无法强制加密；字段注释保留，需应用层写入密文/掩码（评审确认） |
| 缺 `source_migration`、KYC/KYB、直连合单子单 | **未在本期 132 表中**，未擅自新增；需先改 02/26/§3 与需求，再补 V7 |
| `saas_usage`/`saas_bill` 缺字段/状态/多版本 | 按 02/26 现有字段生成；缺口需业务补充后再加列 |
| `tenant_lifecycle` 一租户一行冲突 | 按 02/26 生成；唯一键与迁移记录关系待 02 维护方确认 |

## 5. 验证证据（本机）

```text
# 空库 clean + migrate（每个 schema）
mvn -N flyway:clean flyway:migrate -Dflyway.url=jdbc:mysql://127.0.0.1:3307/<schema> ... -Dflyway.locations=filesystem:db/flyway/<schema>

# 二次 migrate（幂等）
# platform/tenant/summary/archive/sandbox 均返回 "up to date"

# validate
# platform 5 个迁移、tenant 4 个、summary 1 个、archive 1 个占位、sandbox 1 个占位，全部 exit 0

# 结果
logical_table_names = 132
physical_tables: platform 97 / tenant 42 / summary 5 / archive 0 / sandbox 0
columns: platform 1644 / tenant 689 / summary 71
flyway_schema_history: 每个 schema 1 张
```

完整输出见 `docs/evidence/phase1/ddl-verification.txt`。

## 6. 已知偏差与风险

| 编号 | 事项 | 影响 | 处理 |
|---|---|---|---|
| DDL-01 | 未使用 Compose 数据库验证 | 用户要求 Compose，本机 Docker CLI/daemon 不存在 | 改用本机 MySQL 8.4.9；Compose 文件已就绪，待装 Docker 后复跑 |
| DDL-02 | Flyway 10.10 对 MySQL 8.4 提示"未测试，最高支持 8.1" | 仅警告，执行成功 | 生产对齐 MySQL 8.0/8.1，或升级 Flyway 10.20+ |
| DDL-03 | 分区仅建 `p202612` + `pmax` | 未做月度滚动 | T-37 归档任务上线前补分区管理脚本 |
| DDL-04 | `P/T` 同构表物理双份 | 迁移记录与表数按物理计 | 应用层按归属写入，禁止双写同一业务事件 |
| DDL-05 | 索引 >5 的 5 张表 | 写入成本/评审要求 | 评审决定收敛方案后再生成 V8（不得改已执行脚本） |
| DDL-06 | Memurai Developer 仅限开发、10 天自动停机 | 本地 Redis 7 验证可用，生产不可用 | 生产用授权 Redis 7 或 Compose `redis:7` |
| DDL-07 | 未落正式库 | 评审前禁止 | 评审通过后按环境执行，先备份/影子库 |

## 7. 回滚策略

- 本期**未对正式库执行**，无生产回滚动作。
- 本地回滚：`mvn -N flyway:clean`（仅限本地五个 schema）后重新迁移；或 `DROP DATABASE` 重建。
- 正式库落库时：先全量备份 + binlog 位点；每个批次附反向脚本（按依赖逆序 DROP 表）；失败时恢复备份，禁止对已执行 V 脚本改写。
- 已执行 Flyway 脚本永不修改；修复一律新增 V8+。

## 8. 评审签字项

- [ ] 逻辑 132 / 物理 144 口径确认
- [ ] V1–V7 批次归属确认
- [ ] P0 五项关闭确认
- [ ] P1 处理项与未闭环项（source_migration/KYC/KYB/直连子单、saas 字段、tenant_lifecycle）确认
- [ ] 索引 >5 的 5 张表收敛方案确认
- [ ] 分区滚动策略确认（p202612 + pmax 是否接受）
- [ ] 通过后在 staging 空库复跑，再按环境落库
