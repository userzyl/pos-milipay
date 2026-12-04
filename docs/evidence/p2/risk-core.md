# P2-05 pay-risk 风控合规 证据

> 日期：2026-12-04
> 环境：本地 JDK 21 + `mvn -B -T 1C clean package`；运行冒烟连 staging/正式共用库 `127.0.0.1:3306`（MySQL 8.4.9），Redis 未参与风控判定。
> 结论：**P2-05 核心切片完成**。同步判定、名单、等级、巡检、AML、司法保全、取证包、司法协查、处置记录已实现并有单测与真实库冒烟；规则发布版本化与一键回退实测通过。
> 未完成（明确不计为完成）：交易链接入（P2-07）、退款/结算保全阻断调用（P2-08/13）、错误码数值注册（P2-14）、op_log 审计落库（P2-12）、名单模糊匹配（受 T-85 仅存哈希限制）。

## 1. 文档引用（开工前阅读）

| 文档/章节 | 用途 |
|---|---|
| `01-产品业务层/19-风控规则与名单.md` §2–§11 | 规则四元组、三类名单、五类结局、等级联动、复评、AML 幂等、保全三条链、取证/协查、验收 17 条 |
| `02-技术实现层/13-错误码状态码与字典.md` §2.1/§2.5 | `10200012` 风控规则拒绝、`10500002` 非法状态、`10100001` 参数缺失；确认无 RISK_UNAVAILABLE/LEGAL_HOLD 独立数值码 |
| `02-技术实现层/26-全量数据库设计与表结构.md` §13 T-84～T-92、§17 T-126 | 10 张表字段、唯一键、索引与保全/取证/协查约束 |
| `01-产品业务层/07-8-开放平台接入-FRS.md` | 风控由平台统一持有的边界；开放入口不在本模块 |
| `02-技术实现层/09-系统架构与模块依赖.md` | risk 只依赖 channel/merchant 查询契约，不反向依赖 |

## 2. 交付内容

### 2.1 契约（pay-contracts）

- `com.pay.milipay.contracts.risk.RiskApi`（v1）：
  - `RiskRequest`：tenant/mch/payNo/scene/amountFen/region/ipHash/deviceHash/occurAt/recentCount；不接收明文 IP。
  - `RiskDecision`：`PASS/REJECT/REVIEW` + 命中明细 + reason。
  - `evaluate()`：同步判定，失败语义固定 fail-closed。
  - `underLegalHold(tenantId, scopeType, scopeRef)`：保全前置查询，参数缺失或查询失败返回 true。

### 2.2 领域与引擎（pay-risk）

| 类 | 说明 |
|---|---|
| `domain/RiskGrade` | LOW/MID/HIGH + 兼容 L1–L4；未知等级按 HIGH 最严 |
| `domain/RiskPolicy` | T+1/T+7、巡检 24/12/6 月、新增接收方、双人复核、大额转人工 |
| `domain/RiskHash` | 名单对象值 SHA-256，不明文存卡号/IP |
| `service/RiskRuleEngine` | 纯计算：名单白>黑>关注；规则按 priority；6 维条件；无效规则/未知维度 REVIEW；跨零点时段 |
| `service/RiskEvaluationService` | 平台库加载规则/名单；80ms 默认超时预算；命中写 `risk_hit`（含 rule_version）；超时/异常/缺租户一律 REJECT |
| `service/RiskRuleAdminService` | 四元组校验；每次发布新版本，旧版本 EXPIRED；一键回退立即生效；停用 |
| `service/RiskListService` | 三类×五对象；摘要存储；重复登记幂等；移除只改状态 |
| `service/RiskLevelService` | 等级史；升档可自动、降档必须人工且单次一档；复评只升不降 |
| `service/RiskInspectionService` | 定期/触发式；下次时间按等级周期；触发式 7 天 |
| `service/AmlReportService` | 报送号幂等，重复提交 created=false |
| `service/LegalHoldService` | 来函单位+文号必填；默认阻断 ARCHIVE/DESTROY/CLEANUP；解除留审批人 |
| `service/EvidencePackageService` | 岗位白名单 + 审批人必填；摘要固化 |
| `service/JudicialAssistService` | 无文号不登记；执行双人且不同人；重复执行幂等 |
| `service/DispositionService` | 处置只增不改；人/理由/期限三必填；tenant 库 |

### 2.3 装配与接口

- `MybatisSessionConfig`（`pay.db.enabled`）统一提供 platform/tenant 会话工厂；原 `TenantMybatisConfig` 删除，消除“平台会话工厂依赖 merchant 开关”的隐式耦合。
- `MapperScannerConfig`：`riskMapperScanner`→platform；`riskTenantMapperScanner`→tenant（处置表）；两者包路径分离，避免递归重复扫描。
- `RiskConfig`：判定线程池 4 守护线程，与 Web 线程隔离。
- `RiskAdminController`：`/v1/admin/risk/*` 27 个端点（规则/名单/判定/等级/巡检/AML/保全/取证/协查/处置），全部要求 `DataScope.PLATFORM`；取证岗位取自服务端会话 `roles`。

## 3. 测试

命令与结果：

```text
./mvnw -B -pl pay-modules/pay-risk -am test
Tests run: 50, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS

./mvnw -B -T 1C clean package
Tests run: 167, Failures: 0, Errors: 0, Skipped: 0   (全仓，含 ArchitectureTest 8)
BUILD SUCCESS
```

新增 50 个单测覆盖：

- 规则：命中/未命中、优先级合并、BLOCK 压 REVIEW、EXPIRED/未生效忽略、非法条件/未知维度 REVIEW、跨零点时段。
- 名单：黑/白/关注、白名单豁免并保留双命中、租户范围不串、IP/设备哈希匹配、缺租户拒绝。
- 判定服务：超时/引擎异常/持久化失败 fail-closed、命中含 rule_version、保全查询异常 fail-closed。
- 等级：默认 LOW、自动升档、降档未人工拒绝、跨档直降拒绝、复评不自动降、未知值按最严。
- AML：重复报送不二次入库；非法类型拒绝。
- 保全：来函单位/文号必填、默认三链阻断、解除需审批人。
- 取证：岗位白名单、审批人必填、摘要保留。
- 协查：无文号拒绝、同一执行人拒绝、双人执行、重复执行幂等。
- 处置：三项必填、范围校验、追加编号。
- 规则管理：维度/动作/条件校验、版本递增、回退。

## 4. 运行冒烟（真实 3306 库）

应用以临时本地配置启动（`pay.risk.enabled=true`，`eval-timeout-ms=200`；配置运行后删除，未入库），`/actuator/health`=UP，平台管理员登录 200。

| 场景 | 请求 | 实际结果 |
|---|---|---|
| 发布规则 | `POST /v1/admin/risk/rule` `R_SMOKE1` AMOUNT GTE 1000 BLOCK | 200，`rule_version=v1`，EFFECTIVE |
| 登记黑名单 | `POST /v1/admin/risk/list` MCH=M_SMOKE | 200，`object_hash=7d81…`，ACTIVE |
| 同步判定 | `POST /v1/admin/risk/evaluate` 金额 5000 | 200，`decision=REJECT`，2 条命中（LIST + RULE），均带版本 |
| 命中落库 | `SELECT risk_hit` | 2 行，`rule_version` 分别 `LIST` / `v1` |
| AML 首次/重复 | `POST /v1/admin/risk/aml/report` 同 `AR_SMOKE1` 两次 | 第一次 `created=true`；第二次 `created=false`，库中仍 1 行 |
| 保全登记 | `POST /v1/admin/risk/hold` MCH=M_SMOKE | 200，`block_targets` 含三条链，ACTIVE |
| 保全检查 | `GET /v1/admin/risk/hold/check` | `data=true` |
| 等级升档 | `POST /v1/admin/risk/level/change` HIGH | 200，policy：T+7/6 月/禁新增接收方/双人复核 |
| 未授权降档 | manual=false 降到 MID | 400 `10500002`“降档必须人工确认”（HTTP 与业务码分离） |
| 规则新版本 | 再次发布同规则号 | 200，`v2`；库中 v1 EXPIRED |
| 规则回退 | `POST /v1/admin/risk/rule/rollback` v1 | 200；库中 v1 EFFECTIVE、v2 EXPIRED |
| 处置记录 | `POST /v1/admin/risk/disposition` | 200；落 `mili_pay_tenant.disposition_record` |
| 取证包 | `POST /v1/admin/risk/evidence`（ADMIN 在临时白名单） | 200，generated_by 取会话账号 |
| 协查执行 | 同一人执行 | 400 `10500002`“执行人不得为同一人” |
| 协查执行 | 两名不同人 | 200，executed_at 写入，executor1/2 入库 |

冒烟数据已按 `T_SMOKE / M_SMOKE / R_SMOKE1 / AR_SMOKE1 / RL… / LH… / EP… / JA…` 精确删除；复查各表计数 0。未执行 Q-25 seed 清理。

## 5. 已知缺口与后续任务

| 项 | 现状 | 解除条件 |
|---|---|---|
| 交易链接入 | `RiskApi` 未被 trade/reverse/settle 调用 | P2-07 下单前置、P2-08 退款冻结、P2-13 结算前置 |
| 保全阻断资金动作 | `underLegalHold` 可用，调用方未接 | 同上；接入时映射 `50200007` 或新增合规码 |
| `RISK_UNAVAILABLE` / `LEGAL_HOLD` 数值码 | 02/13 未注册；判定结果 reason 已返回 | P2-14 契约收口时统一注册 |
| 名单模糊匹配 | T-85 仅存哈希，当前精确匹配 | 若需模糊，需新增索引/前缀列并评审 DDL |
| 解除保全的解除文书引用 | T-90 无该列，当前只存审批人 | 新增列需迁移与评审，或落审批单（approval_order） |
| op_log 审计 | 未写；接口已保留操作人/依据字段 | P2-12 治理域接入 |
| 频次维度 | `recentCount` 由调用方统计传入 | P2-07 交易统计接入 |
| 规则条件窗口 | 条件 JSON 支持 op/value/value2，窗口统计在调用方 | 如引入窗口聚合需单独设计 |

## 6. CI

- 提交 `ed296b8` 推送 `origin/main` 触发 CI run **#18**（workflow `ci`，run id 47348490515）。
- 结果：`completed / success`；`https://github.com/userzyl/pos-milipay/actions/runs/47348490515`。
- 说明：CI 在 GitHub 托管 Runner 运行文档基线 → JDK21 → `mvn verify` → SHA 制品；与此前 Q-16 的“无远端 Runner”状态不同，本次已实跑。
