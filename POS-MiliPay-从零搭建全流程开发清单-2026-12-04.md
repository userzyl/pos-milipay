# POS-MiliPay 从零搭建全流程开发清单

> 版本：v1.0（执行版）
> 日期：2026-12-04
> 项目：`D:\Projects\pos-milipay`
> 执行顺序：**后端骨架先行 → 后端业务模块开发 → 前端应用开发与联调 → 全链路测试与部署**
> 依据：`产品业务功能需求.md`（业务源头）、`01-产品业务层`（业务规则补充）、`02-技术实现层`（后端/接口/数据库/权限标准）、`03-前端技术层`（前端版本/工程结构/部署权威）
> 配套规则库：`D:\Projects\pos-milipay\AI-项目规则.md`

## 0. 使用说明

### 0.1 这份清单解决什么

这份清单不是需求摘要，而是可直接用于**排期、派工、验收、追责**的施工图。每个任务都有编号、负责人角色、人天、建议周次、前置依赖、完成标志、校验要点和交付物；每个阶段都有出口门禁（G1–G10），不过门禁不进入下一阶段。

本期范围按产品功能清单执行：**54 项功能、PC 四端 43 页、132 张业务表基线、28 类状态机、38 项定时/运维任务、六套环境、四种部署形态**。收银台 5 页按 `03/F10 §9.4` **本期不建**，只保留后置条目，不纳入前端构建、E2E 和上线范围。

### 0.2 状态、优先级、角色

| 项 | 取值 | 用法 |
|---|---|---|
| 任务状态 | `待开发` / `开发中` / `已完成` / `阻塞` / `后置` | 开工领任务改 `开发中`；完成必须同批回写证据；阻塞写阻塞原因与解除条件 |
| 功能优先级 | `P0` / `P1` / `P2` / `预留` | P0 是资金正确性与可追溯性；不是“工作量大” |
| 缺陷级别 | `P0` 资金/安全/全站不可用；`P1` 主链受阻；`P2` 局部功能；`P3` 体验 | P0/P1 未清零不发布 |
| 负责人 | 角色名，不写个人姓名 | 团队到位后把角色替换为姓名即可排期 |
| 工时 | 人天，1 人天 = 8 小时 | 净开发估算；评审、联调、返工放在阶段缓冲 |
| 周次 | `W1`–`W32` | 以项目启动周为 W1；按依赖重排，不按自然月硬切 |

角色缩写：

| 角色 | 职责 |
|---|---|
| `PM/BA` | 范围、验收口径、跨方协调、需求变更 |
| `BE-Lead` | 后端架构、模块边界、契约评审、代码评审 |
| `BE-A/B/C` | 身份/渠道/商户/交易/资金/对账等后端开发 |
| `FE-Lead` | 前端架构、共享包、页面注册表、构建与部署 |
| `FE-Dev-A/B/C/D` | op / sp / mch / dm 四端页面与组件 |
| `QA-Lead` / `QA-Dev` | 测试策略、用例、自动化、验收证据 |
| `DBA/Ops` | 数据库、环境、CI/CD、部署、监控、回滚 |
| `SRE/安全` | 安全评审、越权、密钥、等保、应急（可由 BE-Lead/DBA 兼任，但职责不能省） |

### 0.3 来源优先级与冲突裁决

同一事项出现多份文档时，按以下顺序裁决，不允许“各写一套”：

| 顺序 | 文档 | 裁决范围 |
|---|---|---|
| 1 | `产品业务功能需求.md` | 做什么、给谁用、范围、监管红线、功能优先级 |
| 2 | `01-产品业务层` | 业务规则、状态机、页面清单、FRS、数值口径、验收场景 |
| 3 | `02-技术实现层` | 后端技术栈、模块边界、数据库、接口、权限、隔离、部署、测试 |
| 4 | `03-前端技术层` | 前端版本、工程结构、分层、编码、构建、Nginx、性能预算 |
| 5 | 本清单 | 只做施工编排；与上游冲突时以上游为准，并在 `AI-项目规则.md` 登记 |

已发现的冲突，本清单采用以下裁决，不再回改源文档：

| 冲突 | 采用 | 理由 |
|---|---|---|
| 前端版本：`02/10 §2.4.2` 写 Node 20 / Vite 5 / Ant Design Vue 4 / Pinia 2 | **采用 `03/F10 §2.4`：Node 22.13.0、pnpm 11.16.0、Vite 8.4.1、antdv-next 1.8.3、Pinia 3.0.4、Vue 3.5.47、TS 5.9.3** | `03` 是前端版本与工程结构的专门卷，且逐项实测 |
| 页面口径：`01/08` 列 48 页（含收银台 5 页） | **本期 PC 四端 43 页；收银台 5 页后置** | `03/F10 §9.4` 明确本期不建；48 = 43 + 5 |
| 前端令牌：`F14` 曾写 `sessionStorage` | **HttpOnly Cookie；前端不读、不写、不转发** | `03/F11 §4.3`、`F15 G3`、`02/06 §3.4` |
| 页面注册：F14 曾写运行时 `page-schema` | **编译期 `page-registry.ts`；不存在运行时 page-schema 接口** | `F14` v1.1 修正、`F10 §10`、`F11 §4.1` |
| 包管理：`02/10 §2.4.3` 写 `package-lock.json` | **前端 pnpm + `pnpm-lock.yaml`；后端 Maven** | `03/F10 §2.2` 为前端权威 |
| 前端起始周：计划稿曾写 W13 | **本清单改为 W18**，因为 `P3-01` 依赖 `P2-14`（W17） | 依赖优先；总人天不变，见 §1.10 |

### 0.4 任务卡的固定字段

每个任务必须同时具备以下 9 项；缺一项不得进排期表：

1. 任务编号与名称
2. 负责人角色
3. 预估工时（人天，折合小时）
4. 建议周次
5. 前置依赖（任务号，不用“相关模块”这种模糊表述）
6. 完成标志（可观察的结果）
7. 校验要点（命令、断言、证据）
8. 交付物（代码/脚本/文档/报告）
9. 追溯来源（需求/文档章节/缺陷号）

### 0.5 工时与排期口径

- 总净工时：**356 人天**；20% 缓冲 **71 人天**；含缓冲 **427 人天**（3,416 小时）。
- 阶段小计：P1 **57**、P2 **150**、P3 **74**、P4 **75**。
- 排期按“依赖优先 + 关键路径”重排：P1 W1–W4，P2 W5–W17，P3 W18–W25，P4 W26–W31，缓冲 W31–W32。
- 并行原则：后端按模块依赖并行；前端在 P3-05 页面注册表冻结后四端并行；测试在 P4-01 计划批准后分层并行。
- 任何任务实际工时超过估算 30%，当天在 `AI-项目规则.md` 登记原因与纠偏；不得用“加班”静默消化。

### 0.6 完成与证据

“代码写完”不算完成。完成必须同时满足 `02/23 §3` 的 16 项 DoD，并附证据包：命令、退出码、日志片段、截图/录屏、测试报告、`request_id`、迁移校验结果、回滚说明。任务卡状态与证据必须**同批提交**；事后补状态视为无效。

---

## 1. 全局基线（开工前统一认知）

### 1.1 项目一句话

POS-MiliPay 是一套面向服务商、间连商户、直连商户和平台运营的**单体多模块支付中台**：统一接入微信、支付宝、银联/银行、数字人民币等渠道，提供进件、路由、交易、退款、分账、结算、对账、风控、开放 API 和 SaaS 治理能力；平台不触碰客户资金，资金动作由持牌机构执行。

### 1.2 后端技术栈（以 `02/10 §2.4` 为准）

| 层 | 选型 | 版本基线 | 硬约束 |
|---|---|---|---|
| 语言 | Java | 21 LTS（Temurin） | 禁止 preview；生产禁止 `--enable-preview` |
| 框架 | Spring Boot | 3.x，当前锁 3.2+ | JDK 21 配 Boot 3.x；大版本升级单独评审 |
| Web | Spring MVC | 随 Boot | **不引入 WebFlux** |
| 持久层 | MyBatis-Plus | 3.5.x | 禁止 ActiveRecord；禁止 XML 外拼 SQL |
| 数据库 | MySQL | 8.0 | `utf8mb4`；`STRICT_TRANS_TABLES`；分区表遵守 26 号约束 |
| 连接池 | HikariCP | 随 Boot | 按域分池；批处理池上限低于交易池 |
| 迁移 | Flyway | 随 Boot BOM | 只增不改；`validateOnMigrate=true`；失败拒绝启动 |
| 缓存 | Redis | 7.x | 必须 TTL；额度键禁止 `FLUSHALL` |
| 消息 | RocketMQ | 5.x | 一期单节点；Outbox 兜底 |
| 对象存储 | MinIO | 最新稳定版 | 桶按环境隔离；文件摘要校验 |
| 定时任务 | XXL-JOB | 按部署清单 | 分片参数变更必须发版 |
| 日志 | SLF4J + Logback | 随 Boot | 业务日志与 `audit.json.log` 分离 |
| 构建 | Maven | Maven Wrapper 3.9.x | 根 `dependencyManagement` 唯一锁版本；子模块不写版本 |

### 1.3 前端技术栈（以 `03/F10 §2.4` 为准）

| 组件 | 锁定版本 | 备注 |
|---|---|---|
| Node.js | **22.13.0** | 构建期，不进生产运行时 |
| pnpm | **11.16.0** | 只用 pnpm；禁止 npm/yarn 混用 |
| Turbo | **2.11.13** | monorepo 任务编排 |
| TypeScript | **5.9.3** | `strict: true`、`noUncheckedIndexedAccess: true` |
| Vue | **3.5.47** | 一律 `<script setup lang="ts">` |
| Vite | **8.4.1** | 四端独立构建 |
| Vue Router | **4.6.5** | history 模式，按端 `base` |
| Pinia | **3.0.4** | 只存会话、字典、UI 状态，不存业务长态 |
| antdv-next | **1.8.3** | 不是 Ant Design Vue 4.x；npm 只有 1.0.0–1.8.3 |
| VueUse | **14.4.0** | 组合式工具 |
| vue-tsc | **3.3.14** | 类型检查 |
| Vitest | **5.1.2** | 单测 |
| @vue/test-utils | **2.6.0** | 组件测试 |
| jsdom | **31.0.1** | DOM 环境 |
| ESLint | **10.16.0** | 含 `eslint-plugin-vue 10.13.0`、`typescript-eslint 8.74.0` |
| Prettier | **3.10.2** | 格式化 |
| Stylelint | **18.2.0** | 含 `stylelint-config-standard 40.0.0` |
| commitlint | **21.3.0** | 五段提交校验 |
| husky | **9.1.7** | Git hooks |
| lint-staged | **17.6.3** | 暂存区检查 |

**禁止项**：`^`/`~` 版本范围、`package-lock.json`、`npm install`、`yarn`、`base:'./'`、`alias` 叠加 `try_files`、生产 sourcemap、前端解析 JWT 取权限、`localStorage/sessionStorage` 存令牌。

### 1.4 工程骨架（18 个顶层单元 + 契约子模块）

```text
pos-milipay/
├─ pom.xml                         # 根 BOM / dependencyManagement
├─ pay-boot/                       # 唯一启动模块，PayApplication，8080
├─ pay-modules/
│  ├─ pay-identity/                # 账号、角色、权限、会话、租户租约
│  ├─ pay-channel/                 # 渠道、号源、成本、场景、维护窗口
│  ├─ pay-merchant/                # 服务商、商户、门店、终端、应用、进件、费率
│  ├─ pay-route/                   # 路由规则、权重、降级
│  ├─ pay-risk/                    # 规则、名单、评级、AML、保全、处置
│  ├─ pay-access/                  # 入口过滤器链：鉴权、验签、限流、净化、灰度
│  ├─ pay-trade/                   # 下单、支付单、轨迹、关单、补单、异常
│  ├─ pay-reverse/                 # 退款、分账回退、争议、拒付
│  ├─ pay-notify/                  # 站内信、邮件、短信、Webhook 投递
│  ├─ pay-settle/                  # 账户、余额、流水、结算、分润、划付、发票
│  ├─ pay-recon/                   # 对账批次、明细、差异、调账、价税巡检
│  └─ pay-govern/                  # 审批、配置、任务、告警、工单、审计、SaaS
├─ pay-shared/
│  ├─ pay-common/                  # 无业务语义的基础设施
│  ├─ pay-kernel/                  # 金额、费率、分账、限额、尾差纯算法
│  ├─ pay-contracts/               # 11 个域 API 契约，不依赖实现
│  ├─ pay-isolation/               # 租户上下文、SQL 谓词校验、隔离测试基座
│  └─ pay-adapters/                # SPI + wxpay/alipay/unionpay/dcep
├─ pay-web/                        # 前端 monorepo，见 §1.6
├─ db/flyway/{platform,tenant,summary,archive,sandbox}/
├─ deploy/{docker,systemd,baota,1panel,nginx,config}/
├─ docs/                           # ADR、registry、验收证据
└─ scripts/                        # 文档基线、迁移、smoke、回滚
```

**模块分母**：12 个业务模块 = `pay-access` + 11 个业务域；`pay-boot` 是唯一可启动进程，业务模块没有启动类、没有独立端口、没有独立 `application.yml`。

### 1.5 模块依赖与调用铁律

```mermaid
flowchart LR
    BOOT[pay-boot<br/>唯一启动 8080] --> ACC[pay-access]
    BOOT --> ID[pay-identity]
    BOOT --> CH[pay-channel]
    BOOT --> MC[pay-merchant]
    BOOT --> RT[pay-route]
    BOOT --> RK[pay-risk]
    BOOT --> TR[pay-trade]
    BOOT --> RV[pay-reverse]
    BOOT --> NT[pay-notify]
    BOOT --> ST[pay-settle]
    BOOT --> RC[pay-recon]
    BOOT --> GV[pay-govern]

    MC --> CH
    RT --> MC
    RK --> CH
    TR --> RT
    TR --> RK
    TR --> MC
    RV --> TR
    ST --> TR
    ST --> RV
    RC --> ST
    GV -. 只读业务状态/发事件 .-> ID
    GV -. 只读业务状态/发事件 .-> TR
    GV -. 只读业务状态/发事件 .-> ST

    K[pay-kernel] --> C[pay-common]
    CT[pay-contracts] --> C
    ISO[pay-isolation] --> C
    AD[pay-adapters] --> CT
```

**铁律**：

1. 业务模块之间**只准**依赖对方 `pay-contracts` 的 API 或进程内事件；禁止 import 对方 `service/impl`、`repository`、`mapper`。
2. 跨模块**禁止直连对方数据库**；跨库只允许 MQ 事件 + 幂等消费；禁止分布式强事务。
3. `pay-access` 不承载业务规则，不访问业务库；`pay-notify` 只出不进，任何模块不得同步依赖通知成功。
4. `pay-govern` 只读业务状态；审批通过只发事件，由业务模块执行并回写。
5. 状态机写入口唯一：支付单只由 `pay-trade` 写，退款单只由 `pay-reverse` 写，结算/划付只由 `pay-settle` 写。
6. `route_decision_log` 归 `pay-trade` 持有并写入；`pay-route` 只返回决策 VO，不写交易表。
7. 所有金额只用 `BIGINT` 分；费率用 `INT` 基点（bp）；禁止 `double/float/BigDecimal` 跨层传输或落库。
8. A/E 类租户表必须有 `tenant_id`；所有租户 SQL 必须显式谓词；`TenantLineGuardInterceptor` 缺谓词拒绝执行，不自动补全。
9. 未知渠道响应不等于失败：保持“处理中”，进入查单收敛；24h 自动终态只能落“忽略/登记”，不得落“已调账”。
10. 任何失败返回必须有错误码、`request_id`、`retryable`、`action`；禁止只给文案不给码。

### 1.6 前端工程结构（10 个单元）

```text
pay-web/
├─ apps/
│  ├─ op/       # 平台运营，5173，base /admin/
│  ├─ sp/       # 服务商，5174，base /partner/
│  ├─ mch/      # 间连商户，5175，base /mch/
│  └─ dm/       # 直连商户，5176，base /dm/
├─ packages/
│  ├─ shared/   # 口径、字典、金额/状态映射，不依赖 vue
│  ├─ request/  # HTTP 信封、刷新单飞、错误归一
│  ├─ access/   # 权限判定、路由守卫、数据域
│  └─ ui/       # 布局、五态、PayAmount/PayStatusTag/PayDataTable
├─ internal/
│  ├─ tsconfig/ # 统一 TS 配置
│  └─ vite-config/ # 统一构建配置
├─ pnpm-workspace.yaml
├─ turbo.json
└─ package.json
```

依赖方向：`shared` 不依赖任何包；`request` 只依赖 `shared`；`access` 依赖 `shared/request`，不依赖 `ui`；`ui` 依赖 `shared/access`，不依赖 `request`；端可依赖全部；禁止回环。

### 1.7 覆盖口径（本清单的计数基线）

| 维度 | 数量 | 说明 |
|---|---:|---|
| 产品功能 | 54 项 | P0 27、P1 21、P2 3、预留 1；含 P0 的条目合计 29 |
| PC 页面 | **43 页** | op 16 + sp 10 + mch 12 + dm 5 |
| 后置页面 | 5 页 | 收银台 P-CS-01～05，本期不建 |
| 业务表 | 132 张 | 另有 Flyway 历史表 1 张；补表另计，不虚增 |
| 状态机 | 28 类 | 见附录 D |
| 定时/运维任务 | 38 项 | T-01～T-38 |
| 接口基线 | 345 路径 / 388 operation / 428 schema | 以 `02/12 §11` + 代码注解生成；CI 门禁逐项校验 |
| 环境 | 6 套 | local / dev / test / staging / prod / sandbox |
| 部署形态 | 4 种 | Docker Compose / systemd / 宝塔 / 1Panel |

### 1.8 环境、端口、分支

| 环境 | 用途 | 数据 | 访问 |
|---|---|---|---|
| local | 本地开发 | 合成数据；MySQL 3307 | 开发机 |
| dev | 联调 | 合成数据；可重置 | 内网 |
| test | 自动测试 | 每次流水线重建 | CI |
| staging | 预发/压测 | 脱敏数据；接近生产 | 内网 + 白名单 |
| prod | 生产 | 真实数据 | 公网 TLS |
| sandbox | 商户沙箱 | 隔离租户；假渠道/沙箱渠道 | 公网 TLS |

端口基线：`pay-boot 8080`、MySQL `3307`（本地）、Redis `6379`、RocketMQ NameServer `9876`、Broker `10911`、MinIO `9000/9001`、前端 `5173–5176`、Nginx `80/443`。

分支：`main` 受保护；`release/x.y`；`feat/{模块}-{简述}`；`fix/{模块}-{简述}`；`hotfix/{单号}` 从 `main` 出并回合 `main` 与 `release`。提交必须五段：`What/Why/Impact/Verify/Refs`。

### 1.9 统一 DoD（16 项）

功能与 07-x 的 AC 逐条对齐；单测覆盖核心分支且零容忍用例通过；OpenAPI 已更新并 CI 通过；错误码已注册；权限码已注册；日志有 traceId 且无敏感信息；迁移脚本已评审；监控指标已加；文档已更新；回滚方式已说明；验收人按 AC 签字；影响面与回滚已写明；任务卡状态与证据同批回写；评审记录 `pass`（高风险双人）；结果验证报告含命令/退出码/日志/计数；九类跑偏已自查并登记。

### 1.10 排期校准说明

计划稿 v1.3 曾把前端起始写成 W13，但 `P3-01` 的前置 `P2-14` 在 W17，存在依赖倒挂。本清单按依赖重排为 **P3 W18–W25、P4 W26–W31**；总人天 356、缓冲 71、含缓冲 427 不变。所有任务节点以本清单 §6 为准。

---
## 2. 第一阶段：后端基础骨架搭建（W1–W4，57 人天）

### 2.1 阶段目标与出口

**目标**：在写第一行业务代码前，把“版本、工程、数据库、隔离、权限、契约、日志、环境、CI、门禁”十件事一次性做对。阶段出口 **G0/G1**：文档基线可追溯；工程可编译可启动；`/actuator/health` 返回 `UP`；P0 数据库缺陷清零或书面阻断；租户拦截器能拒绝缺谓词 SQL；统一信封、错误码、权限码、traceId 可验证；CI 在干净环境一次通过。

**阶段纪律**：P1-07/P1-08 未过，**禁止写任何业务 Flyway、禁止创建业务表**；P1-01 版本未锁，禁止安装“最新版”；P1-18 规则库未初始化，阶段不关闭。

### 2.2 任务总表

| 编号 | 任务项 | 负责人 | 工时 | 节点 | 前置 | 完成标志 | 校验要点 | 交付物 |
|---|---|---|---:|---|---|---|---|---|
| P1-01 | 技术栈与版本锁定 | BE-Lead、FE-Lead | 1 / 8h | W1 | 无 | 后端/前端版本表签字；根 BOM 与 `package.json` 无动态版本 | `mvn -v`、`java -version`、`node -v`、`pnpm -v` 与基线一致；`grep` 无 `LATEST/RELEASE/*/^` | `docs/tech-baseline.md`、根 `pom.xml`、`package.json` |
| P1-02 | 仓库、分支、提交与 PR 规范 | PM/BA、BE-Lead | 2 / 16h | W1 | P1-01 | `main` 保护；分支命名、五段提交、PR 模板、CODEOWNERS 生效 | 直推 `main` 被拒；缺 `Refs` 的提交被拒；PR 模板 16 项 DoD 可勾 | `.gitignore`、`CODEOWNERS`、PR 模板、commitlint |
| P1-03 | Maven 多模块工程初始化 | BE-Lead | 4 / 32h | W1–W2 | P1-01 | `pay-boot` + 12 模块 + 5 共享库骨架可编译；无业务实现 | `mvn -T 1C clean package` 退出码 0；`pay-boot` 启动 8080；无业务模块启动类 | 根/子 `pom.xml`、目录骨架、Maven Wrapper |
| P1-04 | 基础组件封装（响应/异常/上下文） | BE-A | 2 / 16h | W2 | P1-03 | `Result<T>`、`PageResult<T>`、`BizException`、`GlobalExceptionHandler`、`TraceContext`、`TenantContext` 可用 | 构造业务异常返回统一信封；未知异常不泄露堆栈；`request_id` 必填；分页字段固定 | `pay-common` 组件、异常码基类、单测 |
| P1-05 | 数据库连接与基础框架配置 | BE-B、DBA/Ops | 2 / 16h | W2 | P1-03 | 5 库数据源、MyBatis-Plus、事务、Redis、MQ、Flyway、Jackson 配置可启动 | 本地 MySQL 3307 连接成功；Flyway `validate` 通过；事务回滚用例通过；无密码入库 | `pay-boot` 配置、`MybatisPlusConfig`、`DataSourceConfig` |
| P1-06 | 纯算法内核 `pay-kernel` | BE-B | 2 / 16h | W2 | P1-03 | 金额、费率、分账、限额取严、尾差、六态归一纯函数可用 | 100% 纯函数单测；无 Spring/MyBatis 依赖；边界值/尾差用例通过 | `pay-kernel` 源码与单测 |
| P1-07 | 26 号报告 P0 清零 + 直接阻断 P1 | DBA/Ops、BE-Lead | 5 / 40h | W2–W3 | P1-05、P1-08 草案 | P0 5 项全部关闭；6 项直接阻断 P1 有处置结论；影子表/备份/回滚脚本齐备 | 26 报告 P0 逐项对照；`ERROR 1503` 不再出现；唯一键/索引存在性查询通过；回滚演练通过 | DDL 修复脚本、验证 SQL、回滚脚本、P0 关闭记录 |
| P1-08 | Flyway 基线与七批迁移 | DBA/Ops、BE-B | 8 / 64h | W3–W4 | P1-07 | 5 个 schema 的 Flyway 目录、V1–V7 批次、132 张表基线可重复执行 | 空库 `flyway migrate` 成功；重复执行幂等；`flyway validate` 成功；脚本数/历史表数差异 ≤1 | `db/flyway/**`、基线 checksum、迁移说明 |
| P1-09 | 多租户隔离基座 | BE-A、SRE/安全 | 2 / 16h | W3 | P1-04、P1-05 | `TenantContext`、`TenantLineGuardInterceptor`、A/B/C/E/F 表分类校验可用 | 缺 `tenant_id` 的 SQL 被拒绝并计数；跨租户查询返回空/404 同形；B 类租户写入被拒 | `pay-isolation`、拦截器、隔离单测 |
| P1-10 | 统一 API 信封与契约骨架 | BE-Lead | 3 / 24h | W3 | P1-04 | 成功/失败信封、HTTP 状态与业务码分离、分页/错误字段固定；OpenAPI 可生成 | `code/message/request_id/data/trace_id` 固定；4xx/5xx 不返回 200；springdoc JSON 可拉取 | `ApiEnvelope`、`ErrorResponse`、OpenAPI 配置 |
| P1-11 | 权限、会话与入口过滤器链 | BE-A、SRE/安全 | 3 / 24h | W3 | P1-09、P1-10 | 令牌校验顺序固定；五道闸串行；权限码注册；未认证 401、越权 404 同形 | 令牌签名/过期/版本/租约/角色/数据域逐项失败；`view-as` 写操作拒绝；Cookie 不落 JS | `pay-access` 过滤器链、权限码表、会话配置 |
| P1-12 | 日志、trace、审计与指标埋点 | BE-C、DBA/Ops | 5 / 40h | W3 | P1-04、P1-05 | 业务日志/审计日志分流；traceId 贯穿；关键动作指标可抓 | 日志无身份证/卡号/密钥；`audit.json.log` 独立；`/actuator/prometheus` 可抓 | `logback-spring.xml`、审计 appender、指标注册 |
| P1-13 | 本地开发环境与 Compose | DBA/Ops | 4 / 32h | W4 | P1-05 | MySQL/Redis/RocketMQ/MinIO/XXL-JOB 一键起；健康检查通过 | `docker compose up -d` 后六服务 healthy；端口不冲突；数据卷可重建 | `deploy/docker/docker-compose.dev.yml`、`.env.example` |
| P1-14 | CI/CD 初始化与门禁 | DBA/Ops、BE-Lead | 3 / 24h | W4 | P1-02、P1-03、P1-08 | 干净环境跑通文档、编译、单测、架构、隔离、契约、安全、打包 | CI 全绿；任一门禁失败即阻断；制品带 commit SHA | CI 配置、流水线脚本、制品命名规则 |
| P1-15 | 可观测基座 | DBA/Ops | 3 / 24h | W4 | P1-12 | 指标、日志、trace、健康检查、告警最小集可用 | 健康检查 `UP`；JVM/HTTP/连接池/交易指标可见；P0 告警可触发 | Grafana/Prometheus 配置、告警规则 |
| P1-16 | 架构适应度与依赖门禁 | BE-Lead | 4 / 32h | W4 | P1-03、P1-09 | ArchUnit/依赖扫描可阻断反向依赖、跨模块实现依赖、渠道分支 | 构造反向依赖用例必须失败；模块图 0 环；无 `double/BigDecimal` 金额列 | ArchUnit 规则、依赖图脚本、门禁报告 |
| P1-17 | 骨架验收与 G1 冒烟 | QA-Lead、BE-Lead | 2 / 16h | W4 | P1-07～P1-16 | 骨架验收报告签字；G1 全部通过 | 启动、健康、登录 mock、统一错误、租户拒绝、Flyway、CI 七项证据齐全 | `docs/evidence/phase1/`、G1 报告 |
| P1-18 | 项目规则库初始化 | PM/BA、BE-Lead | 2 / 16h | W1 | P1-01 | `AI-项目规则.md` 非模板；R-001～R-018 有检查方法 | 无 `<...>` 占位；每条有现象/原因/规避/校验；与 26/02/03 对应 | `AI-项目规则.md` |

**合计：57 人天。**

### 2.3 关键任务展开

#### P1-01 技术栈与版本锁定

- 后端锁：JDK 21 Temurin、Spring Boot 3.2+、MyBatis-Plus 3.5.x、MySQL 8.0、Redis 7.x、RocketMQ 5.x、Flyway（Boot BOM）、MinIO、XXL-JOB、Nginx 1.24+。
- 前端锁：以 §1.3 的 22 项版本为准；`packageManager` 写 `pnpm@11.16.0`；`engines.node` 写 `22.13.0`。
- 产物：`docs/tech-baseline.md` 记录每项版本、来源、验证命令、升级规则；根 `pom.xml` 的 `dependencyManagement` 与 `package.json` 是唯一锁点。
- 失败分支：npm registry 不存在 `antdv-next 4.x` 时，**不得**按 `02/10` 粗表写 4.x；按 `03/F10` 的 1.8.3 落地并登记版本陷阱。

#### P1-02 仓库、分支、提交与 PR

- 初始化 `.gitignore`：排除 `target/`、`node_modules/`、`dist/`、`.env`、`*.log`、`*.pem`、`*.key`、本地 `application-local.yml`。
- 提交模板五段必须非空；`Refs` 必须指向任务/需求/缺陷号；禁止“update/修改一下/优化”。
- PR ≤400 行有效变更；资金/权限/隔离变更 ≥2 人评审（含一人非作者团队）；页面变更附前后截图。
- 产物：`CODEOWNERS`、PR 模板、commitlint、husky、lint-staged。

#### P1-03 Maven 多模块工程

```bash
mvn -N wrapper:wrapper -Dmaven=3.9.9
mvn -T 1C clean package
java -jar pay-boot/target/pay-boot.jar --spring.profiles.active=local
curl -fsS http://localhost:8080/actuator/health
```

- 根 `pom.xml` 只做 BOM、插件、模块聚合；子模块不写版本。
- `pay-boot` 只放 `PayApplication`、全部 `application*.yml`、装配依赖；业务模块不得有 `@SpringBootApplication`。
- `pay-contracts` 先建 11 个域 API 的空接口与 DTO 包，禁止依赖 Spring Boot starter/MyBatis。
- 验收：`mvn dependency:tree` 中无业务模块 → 业务模块实现依赖；`jdeps`/ArchUnit 0 环。

#### P1-04 统一响应、异常与上下文

统一成功信封：

```json
{"code":"0","message":"OK","request_id":"req_...","data":{},"trace_id":"tr_..."}
```

统一失败信封：

```json
{"code":"10200003","message":"余额不足","request_id":"req_...","retryable":false,"action":"SWITCH_PAYMENT_METHOD","doc_url":"https://.../errors/10200003"}
```

- `GlobalExceptionHandler` 只捕获到边界；业务异常不得打印 ERROR 堆栈；未知异常必须生成 `request_id` 并返回 500，不返回内部类名/SQL。
- `PageResult<T>` 固定 `{list,total,has_more}`；`page_size` 1–100；深分页另给 `next_cursor`（F15 G5 未确认前只做内部类型，不锁死 JSON 字段）。
- 验收：参数缺失、业务拒绝、未知异常、权限拒绝四类各有一条单测；响应中无堆栈、无 SQL、无密钥。

#### P1-05 数据库连接与基础框架

- `pay-boot` 配置 5 个数据源：`platform`（资金真相，可写）、`tenant`（租户业务，可写）、`summary`（报表，只读）、`archive`（归档，只读）、`sandbox`（沙箱，隔离）。
- Hikari 按域分池：交易池、批处理池、报表池；交易池不跑大查询。
- MyBatis-Plus：禁用 `ActiveRecord`；分页插件；乐观锁插件；租户拦截器在 P1-09 接入。
- 事务：`@Transactional` 只在 service 实现层；禁止跨模块事务；禁止在 Controller 开事务。
- Flyway：`validateOnMigrate=true`、`outOfOrder=false`、失败拒绝启动。
- 验收：本地空库可启动；故意改 Flyway checksum 后启动失败；事务异常回滚且余额/流水一致。

#### P1-06 `pay-kernel` 纯算法

至少实现并锁定：

| 能力 | 输入 | 输出 | 必测边界 |
|---|---|---|---|
| 金额解析/格式化 | 字符串分/元 | `long` 分 | 小数、负数、超长、前导零 |
| 费率计算 | 金额分、费率 bp、封顶/保底 | 手续费分 | 0、1bp、封顶、保底、四舍五入 |
| 分账拆分 | 总分账额、接收方比例 | 各方金额 + 尾差 | 尾差给谁、合计必须等于总额 |
| 限额取严 | 监管 L1、渠道 L2、平台 L3、商户 L4 | 最严值 + 来源 | 任一为 0/空/未知 |
| 六态归一 | 渠道原始状态 | `SUCCESS/PROCESSING/FAIL/CLOSED/UNKNOWN/REFUNDED` | 未知不判失败 |
| 状态机守卫 | 当前态、事件 | 允许/拒绝 + 错误码 | 终态不可逆、非法转移 |

- `pay-kernel` 禁止 import Spring、MyBatis、Redis、MQ、业务模块、`pay-contracts`；单测可在纯 JVM 跑。
- 验收：所有金额/尾差用例 100% 通过；用属性测试（随机金额/比例）验证“分账合计 = 总额”。

#### P1-07 26 号报告 P0 清零与直接阻断 P1

**P0 五项，逐项关闭：**

| P0 | 问题 | 关闭标准 |
|---|---|---|
| P0-1 | `pay_order`、`account_flow`、`recon_detail`、`api_log`、`rpt_trade_daily` 五张分区表主键不含分区键，MySQL 8 报 `ERROR 1503` | 每张表新主键包含分区键；在影子表/备份库验证建表成功；业务唯一性由唯一键补足 |
| P0-2 | `account_flow` 唯一键 `(tenant_id, flow_no)` 漏分区键 `created_at` | 唯一键包含 `created_at`；重复流水插入被拒；分区裁剪可用 |
| P0-3 | `recon_detail` 分区列 `settle_date` 字段不存在；全表无唯一键 | 分区列真实存在；补唯一键（含分区键）；建表/插入/查询验证 |
| P0-4 | `chargeback_case` 索引 `(tenant_id,status,created_at)`、`purge_progress` 索引 `(tenant_id,status)` 引用不存在的 `status` 列 | 要么补列并回填，要么改索引；`SHOW INDEX` 与 `INFORMATION_SCHEMA.COLUMNS` 一致 |
| P0-5 | `sp_contract.version`、`profit_rule.version` 与通用乐观锁 `version INT` 语义冲突 | 业务版本列改名（如 `contract_version`/`rule_version`）或明确隔离；乐观锁 `version` 只做并发控制 |

**直接阻断建表的 P1 六项**：补 `source_migration`、KYC/KYB、直连合单子单；补 `saas_usage`/`saas_bill` 缺字段/状态/多版本；`recon_diff.owner` 允许空；索引数 >5 的表收敛；`sms_code` 补 `tenant_id` 与唯一键；`settlement_account` 补盲索引。

**执行纪律**：大表禁止直接 `ALTER`；先影子表/gh-ost，双写、切读、回滚；所有 DDL 有备份与回滚脚本；P0 未关闭，P2 业务 Flyway 不得开始。

#### P1-08 Flyway 基线与七批迁移

| 批次 | 范围 | 主要表 |
|---|---|---|
| V1 | 基础运行与身份 | T-01～T-21A |
| V2 | 渠道、号源、路由 | T-22～T-37 |
| V3 | 商户、进件、直连 | T-67～T-83、T-122～T-125、T-128 |
| V4 | 交易、逆向、通知 | T-36、T-38～T-46、T-93/T-94 |
| V5 | 资金、结算、对账 | T-47～T-66 |
| V6 | 风控、开放、治理、SaaS | T-84～T-121、T-126/T-127/T-129～T-131 |
| V7 | 报表、归档、补表与回填 | T-117～T-121、补表、数据回填 |

- 命名 `V{yyyyMMddHHmmss}__{描述}.sql`；一表一脚本或一变更一脚本；已执行脚本永不修改。
- 每个 schema 独立 `flyway_schema_history`；V1–V7 是同一版本带的批次，不是跨 schema 的全局版本号。
- 基线目标：132 张业务表 + 1 张 Flyway 历史表；`saas_entitlement` 建表脚本补齐后脚本数与成功记录同步 +1，不预先虚增。
- 验收：空库全量迁移、重复迁移、失败回滚、checksum 校验、表数/列数/索引数对账五项通过。

#### P1-09 多租户隔离

- 表分类：A（租户业务，可写）、B（平台配置，租户只读）、C（平台资金/治理，租户禁入）、E（服务商归属，平台可读）、F（全局名单，全租户生效）。
- `TenantContext` 只由令牌/网关写入，禁止客户端传 `tenant_id` 决定归属；`X-Tenant-Id` 只能作为平台运维显式代操作参数，且走 `view-as` 审计。
- 拦截器：MyBatis 层检查 SQL 是否含租户谓词；缺谓词拒绝执行并计数；不自动补全。
- 越权返回 404 同形，不返回“无权访问”暴露资源存在；日志记违规但不记敏感字段。
- 验收：A 查 B 空/404；B 租户写入拒绝；C 租户访问拒绝；E 非归属服务商读拒绝；F 全租户命中；轨迹表 UPDATE/DELETE 拒绝。

#### P1-10 API 信封与契约骨架

- HTTP 状态与业务码分离：200 只代表传输成功；400/401/403/404/429/500/503 有明确语义。
- 开放 API 响应签名只放 Header，不进 body；失败响应也签；`GET /v1/helper/ping` 免签。
- 分页请求 `page/page_size`，响应 `{list,total,has_more}`；`page_size` 1–100；导出走异步任务。
- OpenAPI 由 springdoc 扫描注解生成，不维护手写 YAML；每个 operation 必须有 4xx/5xx、请求/响应 schema、成功/错误示例、权限码、幂等标注。
- 验收：缺任一字段，CI 契约门禁失败；错误信封不出现渠道原文/内部类名/SQL。

#### P1-11 权限、会话与入口过滤器链

- 过滤器顺序：trace → 限流 → 认证/验签 → 净化（剥离客户端伪造归属）→ 权限点 → 路由/灰度 → 访问日志。
- 令牌校验顺序固定：签名 → 过期 → 版本号 → 租户租约 → 角色 → 数据域；任一步失败即拒绝，不降级。
- 四端后台用 HttpOnly Cookie；`pay-access` 校验 Cookie 后注入内部 Bearer；业务模块不读 Cookie。
- 开放 API 用应用密钥 HMAC + 时间戳 + nonce；IP 白名单为空 = 拒绝，不是放行。
- `view-as` 只读：写操作一律拒绝；进入/退出各一条审计。
- 验收：未登录 401；越权 404 同形；停用租户/过期令牌/错误版本全部拒绝；Cookie 无 JS 可读副本。

#### P1-12 日志、trace、审计与指标

- 日志字段：`trace_id`、`request_id`、`tenant_id`、`user_id`、`module`、`action`、`result`、`elapsed_ms`；不打印卡号/证件号/密钥/验证码/完整手机号。
- 业务日志与审计日志分离：`audit.json.log` 只追加；资金、权限、配置、导出、代操作必须审计。
- 指标最小集：HTTP QPS/延迟/错误率、下单成功率、未知态占比、回调积压、Outbox 积压、连接池、JVM、慢 SQL。
- 验收：一次请求全链路同 `trace_id`；敏感字段扫描 0 命中；审计日志可检索到操作人/对象/前后值（脱敏）。

#### P1-13 本地环境与 Compose

```bash
docker compose -f deploy/docker/docker-compose.dev.yml up -d
docker compose -f deploy/docker/docker-compose.dev.yml ps
curl -fsS http://localhost:8080/actuator/health
```

- 服务：MySQL 8（3307）、Redis 7（6379）、RocketMQ 5（9876/10911）、MinIO（9000/9001）、XXL-JOB（8088）。
- `.env.example` 只放占位符；真实密钥进环境变量/KMS；`application-local.yml` 不入库。
- 验收：全新机器按 README 五条命令启动；数据卷删除后可重建；服务健康检查全绿。

#### P1-14 CI/CD 初始门禁

```bash
mvn -B -T 1C clean verify
mvn -B -pl pay-kernel,pay-isolation -am test
mvn -B -pl pay-boot -Dspring.profiles.active=test spring-boot:run
pnpm install --frozen-lockfile
pnpm -r lint && pnpm -r typecheck && pnpm -r test && pnpm -r build
```

- 阶段：文档基线 → 编译 → 单测 → 架构/依赖 → 隔离 → 契约 → 安全扫描 → 制品。
- 文档基线当前必须处理 `verify-doc-baseline.ps1` 的 `基线 40 / 实际 58` 不一致；未修则 CI 文档门禁保持失败，不得用 `continue-on-error` 绕过。
- 制品命名：`pay-boot-{version}-{commitSHA}.jar`；前端四端 `dist` 各带 `build-meta.json`（commit、时间、版本、base）。
- 验收：任一门禁失败即红；干净环境可复现；制品可追溯到 commit。

#### P1-15 可观测基座

- `/actuator/health`、`/actuator/prometheus` 仅内网/白名单；生产不暴露敏感 env。
- 告警最小集：5xx 比例、下单 P99、回调积压、Outbox 积压、余额恒等式失败、Flyway 失败、磁盘/连接池。
- 验收：逐条告警可触发；告警带 runbook 链接；无“只告警无处置”。

#### P1-16 架构适应度门禁

ArchUnit/自定义规则至少覆盖：

1. 业务模块不得 import 其他业务模块的 `service.impl/repository/mapper`。
2. `pay-contracts` 不得依赖 `pay-modules`、`pay-boot`、Spring Boot starter、MyBatis。
3. Controller 不得直接调 Mapper；事务只在 service 实现层。
4. 渠道差异不得出现在主干 `if (channelCode...)`；只在 `pay-adapters`。
5. 金额列/字段不得出现 `double/float/BigDecimal`；统一 `long` 分。
6. A/E 表不得缺 `tenant_id`；缺谓词 SQL 必须被拦截。
7. 状态机写入口唯一；`route_decision_log` 只能由 `pay-trade` 写。
8. 依赖图 0 环；`pay-boot` 不被任何模块反向依赖。

验收：每条规则有“构造违规 → 构建失败”的反向用例；不是只写在文档里。

#### P1-17 G1 骨架验收

七项冒烟：

```bash
# 1 启动
curl -fsS http://localhost:8080/actuator/health
# 2 统一错误
curl -sS -X POST http://localhost:8080/v1/pay/unified -H 'Content-Type: application/json' -d '{}'
# 3 未认证
curl -sS -o /dev/null -w '%{http_code}\n' http://localhost:8080/v1/account/user
# 4 Flyway
mvn -pl pay-boot flyway:validate
# 5 租户拦截
mvn -pl pay-isolation test
# 6 架构门禁
mvn -pl pay-boot -Dtest=ArchitectureTest test
# 7 CI
# 以 CI 最近一次全绿构建号为准
```

验收报告必须含命令、退出码、关键日志、截图/链接；缺一项 G1 不通过。

#### P1-18 项目规则库初始化

- 以 `AI-项目规则.md` 模板为骨架，填项目事实、目录分层、约束、禁止项、SSOT、DoD、已知坑、变更记录。
- 首批规则 R-001～R-018 必须逐条有“现象/原因/规避/校验”；不得只写“注意”。
- 规则库不是一次性文档：每个阶段出口 G9 检查新增问题是否入库；P4-14 终检。

### 2.4 阶段门禁 G0/G1

| 门禁 | 判据 | 不过的后果 |
|---|---|---|
| G0 文档基线 | 文档注册表与实际文件数一致；四层依据可定位；26 报告 P0 有清单 | 不开工 |
| G1 骨架 | 启动、健康、统一错误、未认证、Flyway、租户拦截、架构门禁、CI 八项全绿 | 不进入 P2 |

---
## 3. 第二阶段：后端业务模块开发（W5–W17，150 人天）

### 3.1 拆分原则

- **按业务域边界拆，不按技术分层拆**：一个模块拥有自己的表、状态机、领域服务、契约 API；跨模块只走契约/事件。
- **按依赖优先级排**：身份 → 渠道 → 商户 → 路由 → 风控 → 接入 → 交易 → 逆向 → 通知 → 结算 → 对账 → 治理 → 任务 → 契约收口。
- **每个模块必须交付 7 件**：Flyway 脚本、DO/Mapper、领域服务、Controller/DTO、OpenAPI 注解、单测、模块验收报告。
- **每个模块必须先冻结契约再写实现**：接口路径、DTO、错误码、权限码、幂等标注、状态机事件五样缺一不可。

### 3.2 模块依赖与开发顺序

```mermaid
flowchart LR
    ID[identity] --> CH[channel]
    CH --> MC[merchant]
    MC --> RT[route]
    CH --> RK[risk]
    MC --> RK
    RK --> AC[access]
    RT --> TR[trade]
    AC --> TR
    TR --> RV[reverse]
    TR --> NT[notify]
    TR --> ST[settle]
    RV --> ST
    ST --> RC[recon]
    ID --> GV[govern]
    MC --> GV
    ST --> GV
    RC --> GV
    GV --> JB[jobs]
    RC --> JB
    TR --> OC[OpenAPI 收口]
    ST --> OC
    GV --> OC
```

| 顺序 | 模块 | 前置 | 为什么不能提前 |
|---:|---|---|---|
| 1 | `pay-identity` | P1 骨架 | 令牌、租户、权限码是所有模块的入口 |
| 2 | `pay-channel` | identity | 号源/渠道主数据是商户绑定与路由的前置 |
| 3 | `pay-merchant` | identity、channel | 商户必须绑定渠道/号源；服务商归属决定数据域 |
| 4 | `pay-route` | channel、merchant | 路由候选来自号源，约束来自商户/类目 |
| 5 | `pay-risk` | channel、merchant | 名单/等级/限额依赖商户与渠道 |
| 6 | `pay-access` | identity、channel、merchant、risk | 过滤器链要调用身份/租户/权限/风控 |
| 7 | `pay-trade` | route、risk、access、merchant | 下单要路由决策、风控、限额、商户配置 |
| 8 | `pay-reverse` | trade | 退款/争议必须读原支付单与可退基数 |
| 9 | `pay-notify` | trade、reverse | 事件源来自交易/退款；只出不进 |
| 10 | `pay-settle` | trade、reverse、merchant | 结算依赖已成功交易、退款、商户费率/账户 |
| 11 | `pay-recon` | settle、trade | 对账依赖结算单、支付单、渠道账单 |
| 12 | `pay-govern` | identity、merchant、settle、recon | 审批/配置/SaaS 读业务状态并回写事件 |
| 13 | `pay-jobs` | settle、recon、govern | 38 项任务依赖资金/对账/治理能力 |
| 14 | `pay-openapi` | 全部模块 | 契约收口必须最后做，避免边写边改 |

**已登记的依赖缺口**：商户 ↔ 渠道跨域校验（商户绑定号源时需读渠道能力/状态）在 `02/09` 没有显式列依赖。P2-03 开工前必须补一次契约评审：`MerchantQueryApi` 只读 `ChannelQueryApi`，禁止 merchant 直接查 channel 表；评审记录进 `AI-项目规则.md`。

### 3.3 任务总表

| 编号 | 模块/任务 | 负责人 | 工时 | 节点 | 前置 | 完成标志 | 校验要点 | 交付物 |
|---|---|---|---:|---|---|---|---|---|
| P2-01 | `pay-identity` 身份权限 | BE-A | 10 / 80h | W5 | P1-17 | 四类账号可登录；权限码/数据域/租户租约可用 | 四端登录、刷新、登出、`/me`、`view-as` 只读；跨租户拒绝 | 模块代码、Flyway、OpenAPI、单测 |
| P2-02 | `pay-channel` 渠道号源 | BE-B | 10 / 80h | W5–W6 | P2-01 | 渠道/号源/能力/状态码/成本版本可配可查 | 号源五页签；四要素校验；80% 预警；直连/间连标签不混用 | 模块代码、管理接口、单测 |
| P2-03 | `pay-merchant` 商户进件 | BE-A | 18 / 144h | W6–W8 | P2-02、契约评审 | 服务商/商户/门店/终端/应用/进件/费率可用 | 七步进件；密钥只写不读；费率版本；限额四层；商户隔离 | 模块代码、进件状态机、单测 |
| P2-04 | `pay-route` 路由引擎 | BE-B | 7 / 56h | W8–W9 | P2-03 | 规则/权重/降级可配；决策 VO 可返回 | 五步顺序固定；无候选/全故障/额度 0/死规则/冲突用例 | 模块代码、决策用例、单测 |
| P2-05 | `pay-risk` 风控合规 | BE-C | 7 / 56h | W8–W9 | P2-02、P2-03 | 规则/名单/等级/AML/保全/处置可用 | 命中、名单、超时 fail-closed、保全阻断、处置留痕 | 模块代码、风险 API、单测 |
| P2-06 | `pay-access` 接入层 | BE-C、SRE/安全 | 8 / 64h | W9–W10 | P2-01、P2-02、P2-05 | 五道闸串行；验签/限流/净化/灰度可验证 | 签名错/时间戳过期/重放/IP 空/配额/响应签名/路径族 | 过滤器链、helper API、单测 |
| P2-07 | `pay-trade` 交易主链 | BE-A | 18 / 144h | W10–W12 | P2-04、P2-05、P2-06 | 下单、查单、关单、撤销、补单、异常池可用 | 幂等、金额不符、路由快照、未知态、重复回调、关单前查单 | 模块代码、状态机、单测 |
| P2-08 | `pay-reverse` 退款逆向 | BE-A | 11 / 88h | W12–W13 | P2-07 | 退款、部分退、多次退、争议、拒付可用 | 可退基数、三段冻结、未知保持冻结、拒付冻结/释放 | 模块代码、逆向状态机、单测 |
| P2-09 | `pay-notify` 通知投递 | BE-C | 7 / 56h | W12–W13 | P2-07、P2-08 | 站内信/邮件/短信/Webhook 可投递 | event_id 去重、9 阶退避、死信、通知失败不影响交易 | 模块代码、投递模板、单测 |
| P2-10 | `pay-settle` 资金结算 | BE-B | 15 / 120h | W13–W15 | P2-07、P2-08、P2-03 | 账户/余额/流水/结算/分润/划付/发票可用 | 恒等式、双分录、结算四减项、双人复核、划付不自动 | 模块代码、记账用例、单测 |
| P2-11 | `pay-recon` 对账 | BE-B | 13 / 104h | W15–W17 | P2-10 | 批次/明细/差异/调账/价税巡检可用 | 三轮追平、8 类差异、owner 可空、24h 自动终态、禁止原地重跑 | 模块代码、对账脚本、单测 |
| P2-12 | `pay-govern` 治理与 SaaS | BE-C | 15 / 120h | W14–W17 | P2-01、P2-03、P2-10、P2-11 | 审批/配置/任务/告警/工单/审计/SaaS 可用 | 7 类审批、配置回滚、任务重跑、租户六态、数据销毁 | 模块代码、治理 API、单测 |
| P2-13 | 38 项定时/运维任务 | BE-B、DBA/Ops | 7 / 56h | W16–W17 | P2-10、P2-11、P2-12 | T-01～T-38 可调度、可重跑、可分片 | 分片、重跑权限、日切/封账禁止、账龄升档、告警 | 任务清单、XXL-JOB 配置、演练记录 |
| P2-14 | OpenAPI 与模块 DoD 收口 | BE-Lead、QA-Lead | 4 / 32h | W17 | P2-01～P2-13 | 345 路径/388 operation/428 schema 可生成；字段门禁通过 | 每个 operation 有 4xx/5xx、schema、示例、权限码、幂等标注 | OpenAPI 快照、契约报告、模块 DoD 清单 |

**合计：150 人天。**

### 3.4 模块卡（按开发顺序）

#### P2-01 `pay-identity` 身份权限

| 项 | 内容 |
|---|---|
| 边界 | 账号、角色、权限码、令牌、数据域、租户租约、登录日志、代操作；不承载商户/交易/结算业务 |
| 表（15） | T-07 `user_session`、T-08 `user_device`、T-09 `identity_code`、T-10 `data_scope_rule`、T-11 `tenant_schema_version`、T-12 `sys_user`、T-13 `role`、T-14 `permission_code`、T-15 `role_permission`、T-16 `user_role`、T-17 `tenant_lease`、T-18 `sms_code`、T-20 `view_as_log`、T-21A `act_as_request`、T-131 `tenant_lifecycle` |
| 关键约束 | `sms_code` 必须有 `tenant_id` 与租户前缀唯一键（26 P1）；`tenant_lease` 与 `tenant_lifecycle` 一租户一行不冲突；会话只存服务端，Cookie HttpOnly |
| 接口 | `POST /v1/auth/login`、`POST /v1/auth/logout`、`POST /v1/auth/refresh`、`POST /v1/auth/sms/send`、`POST /v1/auth/sms/login`；`GET/POST /v1/account/user`、`/v1/account/role`、`/v1/account/permission`；`POST /v1/admin/view-as`；`GET /v1/account/me` **（F15 G2 待 02 确认，未确认先 mock）** |
| 业务逻辑 | 四类账号入口；租户只由服务端解析；令牌校验六步；刷新单飞；登出服务端失效；短信 60s 频控/5min 有效/错 5 次作废；数据域五档；`view-as` 进入/退出审计、写操作拒绝 |
| 单测 | 四端登录；跨租户拒绝；过期/刷新/登出；`view-as` 写拒绝；短信频控/爆破；数据域 SQL；权限码缺失拒绝 |
| 交付 | Flyway V1、`IdentityApi`、OpenAPI、权限码种子、登录/登出时序图、单测报告 |
| 完成标志 | 四端可登录；`/me` 返回 account/roles/permissions/data_scope/entry/readonly；401/403/404 同形符合 06 |
| 失败分支 | 令牌过期 → 401；租户停用 → 403；无权限 → 404 同形；短信超限 → 429；`/me` 未确认 → 仅 dev/test mock |
| 来源 | `02/06`、`02/12 §11`、`01/07-1`、F15 G1/G2/G3、26 T-07～T-18、T-20、T-21A、T-131 |

#### P2-02 `pay-channel` 渠道号源

| 项 | 内容 |
|---|---|
| 边界 | 通道商、渠道、号源、容量、场景能力、AppID、参数、健康、成本版本、维护窗口；不写交易 |
| 表（12） | T-22 `channel`、T-23 `channel_capability`、T-24 `channel_status_map`、T-25 `category`、T-26 `source`、T-27 `source_capacity`、T-28 `source_scene`、T-29 `source_appid`、T-30 `source_param`、T-31 `source_health`、T-32 `cost_version`、T-33 `channel_maintain_window` |
| 关键约束 | 号源上下线四要素校验；成本版本只增不改；直连/间连标签同渠道两套配置禁止混用；E 类唯一键按 26 登记；容量预留并发用 Redis+Lua，不能只靠查表 |
| 接口 | 无公开 API；管理族 `/v1/admin/channel/*`、`/v1/admin/source/*`；内部 `ChannelQueryApi` 供 route/merchant 只读 |
| 业务逻辑 | 五页签（容量/场景/AppID/参数/健康）；80% 预警；临时提额；场景三态；状态码字典版本化；维护窗口阻断；健康度含未知态/异常池 |
| 单测 | 容量边界/并发；四要素缺一拒绝；成本版本不可改；维护窗口；直连间连混用拒绝；状态码映射；AppID 冲突 |
| 交付 | V2 迁移、管理接口、`ChannelQueryApi`、号源五页签 DTO、单测 |
| 完成标志 | 号源可建、可配、可上下线；容量/健康可查；路由可读到“可用号源” |
| 失败分支 | 容量不足 → `LIMIT_EXCEEDED`；维护中 → `CHANNEL_MAINTENANCE`；配置缺失 → 拒绝上线；渠道未知 → 不判失败 |
| 来源 | `02/15`、`02/16`、`01/08 §2.1`、26 T-22～T-33 |

#### P2-03 `pay-merchant` 商户进件

| 项 | 内容 |
|---|---|
| 边界 | 服务商、合同、保证金、结算账户、代理/推广员、分润规则、商户、门店、终端、收款码、应用/密钥、费率、限额、变更、直连、进件、资料版本、Webhook |
| 表（24） | T-67～T-83（`sp_profile`、`sp_contract`、`sp_deposit`、`settlement_account`、`agent_relation`、`promoter`、`promoter_relation`、`profit_rule`、`mch_profile`、`material_version`、`mch_app`、`app_secret`、`rate_version`、`store`、`terminal`、`qr_code`、`applyment`）+ T-93 `webhook_endpoint`、T-94 `webhook_delivery`、T-122 `direct_profile`、T-123 `cashier_session`、T-124 `rate_confirm_doc`、T-125 `merchant_limit`、T-128 `mch_change` |
| 关键约束 | `sp_contract.version`、`profit_rule.version` 按 P1-07 改名/隔离；`settlement_account` 补盲索引；`sp_profile.license_no` 禁止明文；密钥只写不读、只展示末 4 位；商户号全局唯一且含租户归属 |
| 接口 | `/v1/partner/*`（服务商）、`/v1/mch/*`（商户/直连）；`POST /v1/mch/apply`、`GET /v1/mch/query`、`POST /v1/mch/apps/{appId}/rotate`；管理族 `/v1/admin/mch/*` |
| 业务逻辑 | 七步进件引擎 + 防重；驳回补件/资料版本；AppID 自动写回；应用六项联调就绪；费率版本/确认书；限额四层取严；代理三级硬约束；变更/注销/数据销毁四件套；直连归属标识=0 |
| 单测 | 同主体重复进件；驳回重提；密钥不可读；费率版本生效时点；限额四层；商户 A 查 B；代理第 4 级拒绝；直连无父商户 |
| 交付 | V3 迁移、进件状态机、管理/商户接口、`MerchantQueryApi`、单测 |
| 完成标志 | 服务商/商户/门店/终端/应用可建；进件可走到已开通；商户端可自查应用；费率/限额可配 |
| 失败分支 | 资料缺失 → 驳回原因；重复进件 → 幂等返回原单；密钥已轮换 → 旧密钥拒绝；限额超限 → 明确码；跨租户 → 404 同形 |
| 来源 | `02/06`、`02/12 §11`、`01/07-2`、`01/08 §2.2/§4.1`、26 T-67～T-83/T-93/94/T-122～125/T-128 |

#### P2-04 `pay-route` 路由引擎

| 项 | 内容 |
|---|---|
| 边界 | 路由规则、权重、降级开关；只返回决策 VO，不写交易表、不写 `route_decision_log` |
| 表（3） | T-34 `route_rule`、T-35 `route_weight`、T-37 `degrade_switch` |
| 关键约束 | 五步顺序固定：资格 → 健康 → 容量 → 成本 → 权重；四分因必须可解释；规则版本/生效时间；死规则 14 天窗口（可配上限 30 天，仅展示趋势） |
| 接口 | 管理族 `/v1/admin/route/*`；内部 `RouteService.decide(command)` 返回候选、淘汰原因、选中、耗时 |
| 业务逻辑 | 候选过滤；故障自动切换；权重轮询/哈希；金额/类目/成本路由；规则冲突检测；无候选明确错误；降级开关可恢复 |
| 单测 | 无候选；全故障；容量 0；成本更高；权重确定性；死规则；冲突规则；决策耗时上限 |
| 交付 | 规则 DTO、决策 VO、管理接口、单测、决策日志字段说明（由 trade 落库） |
| 完成标志 | 给定商户/金额/类目，决策结果稳定可解释；错误码明确；快照字段足够复盘 |
| 失败分支 | 无可用号源 → `NO_ROUTE`；全故障 → `CHANNEL_UNAVAILABLE`；配置冲突 → 拒绝保存；超时 → 降级到安全候选或拒绝 |
| 来源 | `02/16`、`02/09 §5`、`01/07-5`、26 T-34/35/37 |

#### P2-05 `pay-risk` 风控合规

| 项 | 内容 |
|---|---|
| 边界 | 规则、名单、评级、巡检、AML、司法保全、取证包、处置记录；不写交易/结算表 |
| 表（10） | T-84 `risk_rule`、T-85 `risk_list`、T-86 `risk_hit`、T-87 `risk_level`、T-88 `risk_inspection`、T-89 `aml_report`、T-90 `legal_hold`、T-91 `evidence_package`、T-92 `judicial_assist`、T-126 `disposition_record` |
| 关键约束 | 风控超时 fail-closed；名单 F 类全局生效；司法保全阻断资金动作；处置只增不改；规则版本可追溯 |
| 接口 | 管理族 `/v1/admin/risk/*`；内部 `RiskApi.evaluate` 返回通过/拒绝/复核 + 命中规则 |
| 业务逻辑 | 规则优先级；名单精确/模糊；等级联动限额；巡检计划；AML 报送；保全登记/解除；处置动作与证据 |
| 单测 | 命中/未命中；名单；超时 fail-closed；保全阻断退款/结算；AML 幂等；处置留痕；规则版本 |
| 交付 | 规则引擎、名单库、`RiskApi`、管理接口、单测 |
| 完成标志 | 交易前可同步判定；命中可解释；保全/AML 可查；拒付/争议可挂接 |
| 失败分支 | 风控超时 → 拒绝并 `RISK_UNAVAILABLE`；名单服务故障 → 拒绝；保全 → `LEGAL_HOLD`；未知等级 → 按最严 |
| 来源 | `02/13`、`01/07-8`、26 T-84～T-92/T-126 |

#### P2-06 `pay-access` 接入层

| 项 | 内容 |
|---|---|
| 边界 | 入口过滤器链、验签、限流、净化、路径族、灰度路由；不承载业务规则、不访问业务库 |
| 表（4） | T-95 `api_quota`、T-96 `quota_usage`、T-97 `api_log`、T-98 `open_api_version` |
| 关键约束 | 过滤器顺序固定；IP 白名单为空 = 拒绝；开放 API 全量响应签名（含 4xx/5xx/429）；`GET /v1/helper/ping` 唯一免签；路径族只放行 `12 §11` 已登记前缀 |
| 接口 | 全部 `/v1/*` 入口；`GET/POST /v1/helper/ping`、`POST /v1/helper/sign/verify`、`POST /v1/helper/callback/test`、`POST /v1/helper/fee/estimate` |
| 业务逻辑 | HMAC-SHA256 验签；时间戳窗口；nonce 防重放；配额/限流 429 + `Retry-After`；请求净化；响应签名；灰度路由；访问日志 |
| 单测 | 缺签名/错签名/过期时间戳/重放/IP 空/超配额/429/响应签名/未登记路径/生产禁用 helper |
| 交付 | `pay-access` 过滤器链、helper API、签名测试向量、单测 |
| 完成标志 | 开放 API 可被沙箱商户调通；错误响应也带签名；未登记路径不泄漏内部信息 |
| 失败分支 | 签名失败 → 401；IP 拒绝 → 403；限流 → 429；helper 生产禁用 → 明确“不支持”；内部异常 → 500 无细节 |
| 来源 | `02/12 §2–§9/§11`、`02/20`、26 T-95～T-98 |

#### P2-07 `pay-trade` 交易主链

| 项 | 内容 |
|---|---|
| 边界 | 下单、支付单、状态轨迹、归属快照、回调记录、异常单、关单、撤销、补单、决策快照 |
| 表（6） | T-36 `route_decision_log`、T-38 `pay_order`、T-39 `pay_order_trace`、T-40 `order_attribution_snapshot`、T-41 `callback_record`、T-44 `abnormal_order` |
| 关键约束 | 下单落单 + 归属快照 + 决策快照同一事务；`pay_order` 状态机唯一写入口；轨迹只增不改；回调按 `event_id` 去重；未知态保持处理中 |
| 接口 | `POST /v1/pay/unified`、`GET /v1/pay/query`、`POST /v1/pay/close`、`POST /v1/pay/reverse`、`GET /v1/trade/list`；渠道回调入口按 12 §6 登记，不自行发明 |
| 业务逻辑 | 12 项前置校验；创建支付单（`PROCESSING`）→ 渠道调用 → 回调/查单收敛；关单前强制查单；撤销只对可撤销态；补单/异常池；24h 自动终态；状态轨迹含“不转移”记录 |
| 单测 | 同键同参/异参；金额不符；路由快照；渠道超时未知；重复回调；关单前查单；异常池；轨迹只增；退款叠加态 |
| 交付 | V4 迁移、交易状态机、OpenAPI、回调处理、单测 |
| 完成标志 | 沙箱首笔支付可查；回调可收敛；未知态可查单；关单/撤销有审计 |
| 失败分支 | 参数错 → 400；渠道超时 → 保持处理中；金额不符 → 不判成功；重复回调 → 成功且不重复收敛；关单未查单 → 拒绝 |
| 来源 | `02/12 §6/§11`、`02/15`、`02/17T`、`01/07-6`、26 T-36/T-38～41/T-44 |

#### P2-08 `pay-reverse` 退款逆向

| 项 | 内容 |
|---|---|
| 边界 | 退款、退款轨迹、争议、拒付；分账回退由 settle 执行、reverse 发事件 |
| 表（4） | T-42 `refund_order`、T-43 `refund_order_trace`、T-45 `dispute_case`、T-46 `chargeback_case` |
| 关键约束 | 可退基数 = 支付金额 − 已退 − 冻结；三段式预冻结；部分退/多次退；未知保持冻结；拒付/争议冻结与释放同事务 |
| 接口 | `POST /v1/refund/apply`、`GET /v1/refund/query`；管理族 `/v1/admin/refund/*`、`/v1/admin/dispute/*` |
| 业务逻辑 | 退款申请 → 冻结 → 渠道 → 成功/失败/未知 → 人工；超额前置闸门；失败重试；争议举证时限；拒付责任/释放/扣款 |
| 单测 | 超额退款；多次部分退；重复退款；渠道失败；未知冻结；拒付冻结；争议超时；状态非法转移 |
| 交付 | V4 迁移、退款状态机、接口、单测 |
| 完成标志 | 部分退/多次退余额正确；未知不丢冻结；争议/拒付可追踪 |
| 失败分支 | 超可退 → 明确码；重复 → 幂等；未知 → 保持冻结并查单；终态 → 只能新单冲正 |
| 来源 | `02/17T`、`01/07-6`、26 T-42/43/45/46 |

#### P2-09 `pay-notify` 通知投递

| 项 | 内容 |
|---|---|
| 边界 | 站内信、邮件、短信、Webhook 投递、死信；无自有表，写 Outbox，读 merchant 的 `webhook_endpoint`/`webhook_delivery` |
| 表 | 0 自有表；依赖 T-93/T-94 |
| 关键约束 | 只出不进；任何模块不得同步依赖通知成功；`event_id` 去重；9 阶退避；死信可重投；频控/退订 |
| 接口 | 内部 `NotifyApi`；管理族 `/v1/admin/notify/*`（重投/查死信） |
| 业务逻辑 | 消费领域事件 → 模板渲染 → 渠道发送 → 回执 → 失败退避 → 死信；敏感信息掩码；通知失败不影响交易 |
| 单测 | 事件到投递；重复 event_id；退避；死信；频控；模板缺参；通知失败主链不受影响 |
| 交付 | 消费者、模板、重投接口、单测 |
| 完成标志 | 交易/退款事件可触发通知；死信可查可重投；无同步耦合 |
| 失败分支 | 模板缺失 → 死信并告警；渠道 5xx → 退避；超过次数 → 死信；退订 → 跳过 |
| 来源 | `02/09 §3`、`02/25 T-24～27`、26 T-93/94 |

#### P2-10 `pay-settle` 资金结算

| 项 | 内容 |
|---|---|
| 边界 | 账户、余额、流水、凭证、分录、分账、接收方、分润、分润单、结算、划付、保证金、发票、调账 |
| 表（13） | T-47 `account`、T-48 `account_balance`、T-49 `account_flow`、T-50 `voucher`、T-51 `entry`、T-52 `split_order`、T-53 `split_receiver`、T-54 `profit_order`、T-55 `profit_bill`、T-56 `settle_order`、T-57 `payout_order`、T-58 `guarantee_flow`、T-59 `invoice` |
| 关键约束 | 余额变更 + 流水同一事务；借贷平衡；金额只用 long 分；`account_flow` 唯一键含分区键；划付双人复核、永不自动执行；结算公式四减项不可漏 |
| 接口 | 内部 `SettleApi`；管理族 `/v1/admin/finance/*`；`/v1/partner/settlements`、`/v1/mch/settlements` |
| 业务逻辑 | 结算单 = 交易总额 − 手续费 − 退款 − 调账 − 争议冻结 − 欠款抵扣；分润账单/发放；划付草稿→复核→提交→回执；保证金缴/冻/抵/退；发票/红冲只追加；账户恒等式校验 |
| 单测 | 恒等式；并发扣减；尾差；结算四减项；双人复核；划付回执；红冲；保证金抵扣；重复流水 |
| 交付 | V5 迁移、记账引擎、结算/划付接口、单测 |
| 完成标志 | 沙箱交易可生成结算单；余额/流水一致；划付必须双人；发票可查 |
| 失败分支 | 余额不足 → 拒绝；恒等式破坏 → 回滚；同角色复核 → 拒绝；划付未知 → 人工，不自动重试；已封账 → 禁止 |
| 来源 | `02/17T`、`02/25 T-01～T-10`、26 T-47～T-59 |

#### P2-11 `pay-recon` 对账

| 项 | 内容 |
|---|---|
| 边界 | 对账批次、明细、汇总、差异、文件、调账、价税巡检；不直接改交易/结算 |
| 表（7） | T-60 `adjust_order`、T-61 `recon_batch`、T-62 `recon_detail`、T-63 `recon_summary`、T-64 `recon_diff`、T-65 `recon_file`、T-66 `price_tax_check` |
| 关键约束 | 批次只新增；三轮追平；8 类差异；`recon_diff.owner` 允许空；24h 自动终态只落“忽略/登记”；调账双人复核；价税恒等式 |
| 接口 | `POST /v1/recon/batch`（平台内部）；管理族 `/v1/admin/recon/*` |
| 业务逻辑 | 拉取/上传账单 → 解析 → 首轮/追平/终轮 → 平台/渠道双侧匹配 → 差异分类/归属/处置 → 调账 → 关闭；缺页/缺文件可重试 |
| 单测 | 文件缺失；重复批次；三轮；8 类差异；owner 空；24h 自动终态；调账越界；价税不等 |
| 交付 | V5 迁移、对账引擎、差异处置接口、单测、对账报告 |
| 完成标志 | 沙箱账单可对平；差异可归属/处置；调账不自动到已调账；对账单可下载 |
| 失败分支 | 文件缺失 → 告警+人工上传；批次重复 → 新建轮次；差异超时 → 忽略/登记；价税异常 → 阻断结算 |
| 来源 | `02/18T`、`02/25 T-11～T-17`、26 T-60～T-66 |

#### P2-12 `pay-govern` 治理与 SaaS

| 项 | 内容 |
|---|---|
| 边界 | 审批、配置、任务、告警、工单、审计、导出、销毁、公告、SaaS 套餐/订阅/能力/用量/账单、租户生命周期编排（表归 identity，经 `IdentityApi` 读写，不直连）、报表 |
| 表（30） | T-05 `sys_config`、T-06 `config_version`、T-19 `login_log`、T-21 `act_as_log`、T-99～T-102 `saas_plan/subscription/usage/bill`、T-103～T-121（审批/工单/任务/告警/配置/发布/导出/审计/销毁/公告/报表）、T-127 `purge_progress`、T-129 `data_classification`、T-130 `saas_entitlement` |
| 关键约束 | 审批通过只发事件，业务模块执行并回写；配置版本可回滚；任务重跑分级；审计只增；租户六态经 `IdentityApi`，不直写 T-131；能力位与降级分开；数据销毁四件套 |
| 接口 | `/v1/admin/*`；SaaS/租户/账单/审批/工单/配置/任务/告警 |
| 业务逻辑 | 7 类审批（会签/或签/金额阈值/超时升级）；配置分层/热更新边界/回滚；任务看板/重跑；工单 SLA；租户试用→正式→欠费→冻结→注销；SaaS 出账/争议/开票/结清；报表日切 |
| 单测 | 会签/或签；配置回滚；任务重跑权限；租户冻结停新增不停退款；能力位拒绝；账单争议不改原单；销毁审批 |
| 交付 | V6 迁移、治理 API、SaaS 账单、单测 |
| 完成标志 | 审批可走通；配置可回滚；租户六态可演示；SaaS 账单可出；审计可查 |
| 失败分支 | 审批超时 → 升级；配置冲突 → 拒绝发布；任务重跑越权 → 拒绝；租户注销 → 进入注销中，不立即删；销毁未审批 → 拒绝 |
| 来源 | `02/23`、`02/24`、`02/25`、26 T-05/06/T-19/T-21/T-99～T-121/T-127/T-129/T-130；租户六态经 `IdentityApi` 读取 T-131 |

#### P2-13 38 项定时/运维任务

- 分六类：资金 T-01～T-10、对账 T-11～T-17、交易 T-18～T-23、通知 T-24～T-27、准入预警 T-28～T-34、维护 T-35～T-38。
- 分片维度：按渠道、按租户、按商户/单据号取模、平台单实例；同一租户资金任务必须同分片。
- 重跑纪律：资金类双人确认；一小时内第二次走审批；日切/归档/已封账期结算绝对禁止；对账只新建轮次；归档只补不删。
- 验收：每个任务有 cron、分片参数、幂等键、失败重试、告警、手工重跑权限；至少演练一次失败/重跑。
- 完整清单见附录 B。

#### P2-14 OpenAPI 与模块 DoD 收口

- 生成方式：springdoc 扫描 Controller/DTO 注解，不维护手写 YAML；快照入仓，CI 比对。
- 字段门禁：345 路径 / 388 operation / 428 schema 基线；每个 operation 必须有 4xx/5xx、请求/响应 schema、成功/错误示例、权限码、幂等标注。
- 模块 DoD：每个模块的 7 件交付齐备；跨模块依赖 0 环；表归属与 09 §3 一致；错误码/权限码注册；迁移脚本评审；单测覆盖达标。
- 验收：`openapi.json` 可生成；缺字段 CI 失败；模块 DoD 清单逐项签字。

### 3.5 阶段门禁 G2/G3

| 门禁 | 判据 | 不过的后果 |
|---|---|---|
| G2 模块完成 | 12 模块 + 38 任务通过各自 AC；单测/集成/隔离/契约证据齐备；P0/P1 缺陷清零或书面豁免 | 不进入前端联调 |
| G3 架构/契约 | 依赖图 0 环；表归属无冲突；OpenAPI 字段门禁通过；无跨模块实现依赖；无渠道分支进主干 | 不进入 P3-12 联调 |

---
## 4. 第三阶段：前端应用开发与联调（W18–W25，74 人天）

### 4.1 前端目标与硬边界

**目标**：按 `03/F10–F13` 建立 pnpm monorepo，10 个单元可独立构建；四端共用一个布局壳、路由工厂、请求层、组件基座；43 页全部接入编译期页面注册表；联调前关闭 F15 G1–G3；构建产物满足 base、深链、gzip、sourcemap 预算。

**硬边界**：

1. 4 个 PC 端：`apps/op`（`/admin/`、5173）、`apps/sp`（`/partner/`、5174）、`apps/mch`（`/mch/`、5175）、`apps/dm`（`/dm/`、5176）。
2. 4 个共享包：`packages/shared`、`request`、`access`、`ui`；2 个内部包：`internal/tsconfig`、`internal/vite-config`。
3. 43 页：op 16 + sp 10 + mch 12 + dm 5；收银台 5 页 **不建**。
4. 会话只走 HttpOnly Cookie；前端不读、不写、不转发；禁止 `localStorage/sessionStorage` 令牌。
5. 页面注册表是**编译期** `page-registry.ts`；禁止运行时 `page-schema` 接口、禁止页面自注册。
6. 金额只渲染服务端 `*_display` 或 `<PayAmount>`；状态只渲染 `<PayStatusTag>`；权限不足按钮**不显示**，不置灰。

### 4.2 任务总表

| 编号 | 任务项 | 负责人 | 工时 | 节点 | 前置 | 完成标志 | 校验要点 | 交付物 |
|---|---|---|---:|---|---|---|---|---|
| P3-01 | pnpm workspace 与 10 单元初始化 | FE-Lead | 2 / 16h | W18 | P2-14 | `pnpm -r build` 四端通过；10 单元齐全；版本锁定 | `pnpm -v`=11.16.0；无 package-lock；无 `^`；四端 base 正确 | 根配置、10 单元骨架、锁文件 |
| P3-02 | shared / request / access 三包 | FE-Lead | 5 / 40h | W18–W19 | P3-01 | 口径、请求、权限三包可被四端复用 | shared 不 import vue；request 不反向依赖页面；刷新单飞；权限唯一 checker | 三包源码、单测 |
| P3-03 | ui 基座与五态组件 | FE-Dev-A | 5 / 40h | W19 | P3-02 | 布局/表格/查询/五态/金额/状态/权限按钮可用 | 五态可构造；PayAmount 不乘除；PayStatusTag 不硬编码；表格无 index key | `packages/ui`、组件测试 |
| P3-04 | 四端端配置、路由、菜单 | FE-Dev-A | 5 / 40h | W19–W20 | P3-03 | 四端可启动，登录跳转/404/403 正常 | `pnpm dev:op/sp/mch/dm`；base 与路由一致；未登录跳登录；菜单按权限 | 四端 app-config、router、main |
| P3-05 | 编译期页面注册表（43 页） | FE-Lead | 5 / 40h | W20 | P3-04 | `page-registry.ts` 注册 43 页；pageId 唯一；路由/权限/组件可解析 | 43 条计数；重复 pageId 构建失败；未注册路由 404；无 page-schema 调用 | 页面注册表、注册表测试、43 页清单 |
| P3-06 | 运营端 op 16 页 | FE-Dev-A | 15 / 120h | W20–W22 | P3-05 | P-OP-01～16 全部可用 | 每页五态；字段白名单；成本/费率仅财务；批量操作有确认 | op 页面、组件、单测 |
| P3-07 | 服务商端 sp 10 页 | FE-Dev-B | 8 / 64h | W21–W22 | P3-05 | P-SP-01～10 全部可用 | 不显示成本/路由规则；只读自己商户/号源；白标未开通入口不显示 | sp 页面、单测 |
| P3-08 | 商户端 mch 12 页 | FE-Dev-C | 10 / 80h | W21–W23 | P3-05 | P-MC-01～12 全部可用 | 退款按角色；导出限额/水印；设备离线提示；密钥仅末 4 位 | mch 页面、单测 |
| P3-09 | 直连端 dm 5 页 | FE-Dev-D | 4 / 32h | W22–W23 | P3-05 | P-DM-01～05 全部可用 | 归属=0；无服务商层级；结算/应用/签约可用 | dm 页面、单测 |
| P3-10 | 收银台 5 页 | — | 0 | 后置 | — | 本期不建；不进入构建/E2E/上线 | 仓库无 `apps/cashier`；需求变更单批准才启动 | 后置条目 |
| P3-11 | 权限、字段裁剪与只读 | FE-Lead | 4 / 32h | W23–W24 | P3-06～P3-09 | 四端菜单/路由/按钮/列/字段权限一致 | 越权直达 URL 404；按钮不显示；敏感列整列跳过；只读页无写入口 | 权限矩阵、字段裁剪报告 |
| P3-12 | 前后端联调与 F15 收口 | FE-Lead、BE-Lead | 8 / 64h | W24–W25 | P3-11、F15 G1–G3 | 四端登录/刷新/登出/`/me` 真接口通过；mock 关闭 | Cookie 名称/路径族确认；错误 action；分页结构；无手写路径 | 联调记录、F15 确认单 |
| P3-13 | 构建、性能与 F13 对接 | FE-Lead、DBA/Ops | 3 / 24h | W25 | P3-12 | 四端 dist 可部署；深链 200；gzip 达标；sourcemap 关闭 | `pnpm -r build`；base 绝对路径；首屏 gzip ≤200kB；无 `.map` | 四端 dist、构建报告、Nginx 联调记录 |

**合计：74 人天。**

### 4.3 关键任务展开

#### P3-01 workspace 与 10 单元

```bash
corepack enable
corepack prepare pnpm@11.16.0 --activate
pnpm install --frozen-lockfile
pnpm -r typecheck
pnpm -r build
```

- 根 `pnpm-workspace.yaml` 包含 `apps/*`、`packages/*`、`internal/*`。
- 根 `package.json` 写 `packageManager: pnpm@11.16.0`、`engines.node: 22.13.0`；禁止 npm/yarn 脚本。
- `internal/tsconfig` 提供 `base/strict/vue` 三套；`internal/vite-config` 提供四端共用 build/profile。
- 四端 `vite.config.ts` 的 `base` 分别为 `/admin/`、`/partner/`、`/mch/`、`/dm/`；禁止 `./`。
- 验收：10 单元目录齐全；四端空壳可启动；`pnpm -r build` 产出四份 `dist`。

#### P3-02 shared / request / access

| 包 | 做什么 | 禁止 |
|---|---|---|
| `shared` | 金额格式化（只展示）、状态字典、错误码字典、敏感字段清单、校验器、日期/时区 | import vue；做金额乘除；存业务长态 |
| `request` | axios 实例、统一信封解包、错误归一、刷新单飞、取消、超时、request_id 透传 | 页面直接 axios/fetch；自动重试非幂等写；把令牌放 JS |
| `access` | 权限 checker、路由守卫、菜单过滤、数据域、只读判定 | 依赖 ui；解析 JWT；前端自造权限 |

- 刷新单飞三条件：本请求未刷新过、非 `/v1/auth/login|refresh`、错误码匹配；刷新失败统一登出。
- 错误处理：按 `action` 分支；未知 action 降级为通用提示并展示 `request_id`；不解析 `message` 做业务分支。
- 验收：单测覆盖 401 刷新成功/失败、并发刷新只发一次、403/404 同形、分页参数 1–100。

#### P3-03 ui 基座与五态

- 组件最小集：`PayPageHeader`、`PayQueryForm`、`PayDataTable`、`PayState`、`PayAmount`、`PayStatusTag`、`PayPermissionButton`、`PayConfirmModal`、`PayExportButton`。
- 五态：加载、空、错、无权限、只读；每个列表页可构造；空态必须说明原因，不是空白。
- `PayAmount` 只接收 `*_display` 或分转展示，禁止页面 `fen/100`；`PayStatusTag` 只吃状态字典，禁止模板硬编码文案。
- 验收：组件测试 + Story/示例页；键盘可达；`aria` 基本属性；无 `any`/`@ts-ignore`。

#### P3-04 四端端配置、路由、菜单

每端 8 步（F10 §7）：

1. `package.json/index.html/tsconfig.json/vite.config.ts`
2. `src/env.d.ts` 声明 `VITE_*` 与 `*.vue`
3. `src/app-config.ts` 声明 `entry`/数据域/菜单/路由
4. `src/api/instance.ts` + `src/stores/instance.ts`
5. `src/main.ts` 按固定顺序装配
6. `src/router/index.ts` 调 `createConsoleRouter`
7. 未开放菜单 `ready:false` 禁用显示“即将开放”
8. 加入根 `turbo.json` 与根脚本

- 路由守卫：未登录 → 登录；无权限 → 404 同形；只读 → 禁止写路由；白标未开通 → 入口不显示。
- 验收：四端 `pnpm dev:<端>` 可启动；直接访问深链不白屏；404/403 页面可读；菜单与权限一致。

#### P3-05 页面注册表（43 页）

```ts
// apps/<端>/src/router/page-registry.ts（示意，最终以 F10 §10 为准）
export const pageRegistry = [
  { pageId: 'P-OP-01', path: '/admin/channel/sources', permission: 'channel.source.read', component: () => import('@/views/channel/SourceList.vue') },
  // ... 43 条，编译期静态导入
] as const
```

- 注册表是**唯一页面清单**：路由、菜单、面包屑、权限、埋点都从它派生；禁止运行时拉 `page-schema`。
- 43 条 pageId 必须与附录 C 完全一致；重复/缺失构建失败；未注册路径 404。
- 验收：脚本统计 43 条；每条有 route/permission/component；页面组件懒加载 chunk 可构建。

#### P3-06～P3-09 四端页面

- 页面字段以 `01/08 §11` 为上限；服务端裁剪是主，前端敏感字段跳过是兜底。
- 每页交付：页面组件、api 声明、组合式、五态、权限点、单测/组件测试、截图。
- op 16 页：渠道/号源、服务商、商户、直连、路由、交易、财务、风控、开放、SaaS 套餐/租户/账单/续约、治理、号源。
- sp 10 页：首页、商户、号源、路由可见、代理、分润、结算、发票、工单、档案。
- mch 12 页：首页、交易、退款、结算、对账、发票、门店、终端、应用、员工、帮助、档案。
- dm 5 页：首页、交易、结算、应用、档案。
- 验收：每页五态可构造；无权限按钮不显示；关键操作有确认/幂等提示；导出带水印/限额。

#### P3-10 收银台后置

- 本期不建 `apps/cashier`，不纳入构建、E2E、Nginx、上线检查。
- 后置启动条件：需求变更单批准、独立工程预算、一次性令牌方案评审通过、F13 §8.3 特殊要求满足。
- 现在只保留 P-CS-01～05 的页面 ID 与业务规则，防止未来找不到口径。

#### P3-11 权限、字段裁剪与只读

- 菜单/路由/按钮/列/字段五处共用 `access` 的同一 checker；禁止各页面自己写 `if (role === ...)`。
- 无权限按钮不显示；直达 URL 返回 404 同形；只读页面不渲染写按钮/不挂写 API。
- 敏感列命中 `sensitive-fields` 整列跳过，不置空、不置灰；服务端裁剪仍是主防线。
- 验收：用低权限账号遍历 43 页；越权直达 404；响应字段白名单扫描 0 泄漏；只读页无写入口。

#### P3-12 前后端联调与 F15 收口

**联调前置（阻断）**：

| 缺口 | 必须确认 | 未确认时 |
|---|---|---|
| G1 | 登录/登出/刷新的方法、路径、入参、成功响应、刷新是否轮换 Cookie、登出是否服务端失效 | 仅 dev/test MSW mock `/v1/auth/login|refresh|logout` |
| G2 | `/v1/account/me` 返回 account/roles/permissions/data_scope/entry/readonly/tenant | mock 返回，不接真接口 |
| G3 | 四端 Cookie 名称与接口族对应；建议 `POS_<END>_SID`、`Path=/`、`SameSite=Lax`；禁止 `Path=/admin` | 单端联调，不并发登录四端 |

- G4 错误 action：`RETRY/SWITCH_PAYMENT_METHOD/CONTACT_SUPPORT/RELOGIN/NONE` 待 12 确认；未知按 `NONE`。
- G5 分页：`{list,total,has_more}` 待 12 确认；字段变更只改 `request` 一处。
- G6 敏感字段清单：待 05 出机器可读 JSON；前端先按临时清单。
- 联调顺序：登录 → `/me` → 菜单 → 列表 → 详情 → 写操作 → 导出 → 错误分支 → 刷新/登出 → 四端隔离。
- 验收：关闭 mock；四端登录/刷新/登出通过；43 页主流程可走；`grep -rn "/v1/" apps/*/src/api` 每个前缀都能在 12 §11 找到；生产构建 `VITE_USE_MOCK=false`。

#### P3-13 构建、性能与 F13 对接

```bash
pnpm -r build
find pay-web/apps -maxdepth 2 -name dist -type d
grep -R "sourceMappingURL" pay-web/apps/*/dist || true
```

- 四端 `dist` 各自独立；`index.html` 引用绝对 `/<前缀>/assets/...`；生产 sourcemap 关闭。
- 首屏 JS+CSS gzip ≤200kB（F13 实测约 143kB）；antdv chunk ≤120kB；单页 chunk ≤15kB；LCP/CLS/INP 待 staging 实测，不得写“已达标”。
- Nginx 用 `root /srv/pos-web` + releases 软链 + 每端 `try_files ... /<前缀>/index.html`；禁止 `alias`。
- 验收：四端深链刷新 200；资源 200 无 404；gzip 生效；无 `.map`；无 `base:'./'`。

### 4.4 43 页页面矩阵（本期构建范围）

> 字段是服务端允许返回的上限，不是前端全量列；权限码最终以 `02/06 §4.1` 注册表为准，P3-05 冻结；五态统一为“加载/空/错/无权限/只读”。

| pageId | 路由 | 数据域 | 关键字段 | 关键动作 | 权限动作（码值以 06 为准） | 接口族 | 五态/验收 |
|---|---|---|---|---|---|---|---|
| P-OP-01 | `/admin/channel/channels` | PLATFORM | channel_code、channel_name、status、cost_rate（财务） | 查看、上下线 | `channel.source.read` | channel | 五态齐全 |
| P-OP-02 | `/admin/sp` | PLATFORM | sp_no、sp_name、status、deposit（财务） | 查看、审核 | `sp.profile.read` | merchant | 五态齐全 |
| P-OP-03 | `/admin/mch` | PLATFORM | mch_no、mch_name、status、risk_level、rate（财务） | 查看、审核 | `merchant.profile.read` / `merchant.profile.write` | merchant | 五态齐全 |
| P-OP-04 | `/admin/dm` | PLATFORM | mch_no、mch_name、status | 查看 | `merchant.profile.read` | merchant | 五态齐全 |
| P-OP-05 | `/admin/route/rules` | PLATFORM | rule_no、rule_name、status、version_no、hit_count | 查看、编辑 | `route.decision.read` / `route.rule.write` | route | 五态齐全 |
| P-OP-06 | `/admin/trade/orders` | PLATFORM | pay_no、mch_no、amount、status、created_at | 查看、补单/关单 | `trade.order.read` / `trade.abnormal.write` | trade | 五态齐全 |
| P-OP-07 | `/admin/finance/settlements` | PLATFORM | settle_no、gross、net、status | 查看、复核 | `finance.settlement.read` / `finance.settlement.confirm` | settle | 五态齐全 |
| P-OP-08 | `/admin/risk/rules` | PLATFORM | rule_no、rule_name、status、risk_level | 查看、编辑 | `risk.rule.read` / `risk.rule.update` | risk | 五态齐全 |
| P-OP-09 | `/admin/open/apps` | PLATFORM | app_id、app_name、status、webhook_status | 查看、启停 | `gov.config.read` | access/govern | 五态齐全 |
| P-OP-10 | `/admin/saas/plans` | PLATFORM | plan_no、plan_name、tier、status、席位计价（固定不含） | 查看、配套餐 | `saas.plan.read` | govern | 五态齐全 |
| P-OP-11 | `/admin/govern` | PLATFORM | account、role、status | 查看、审批 | `gov.config.read` / `gov.approval.write` | govern | 五态齐全 |
| P-OP-12 | `/admin/channel/sources` | PLATFORM | source_no、channel_name、status、capacity、cost_rate（财务） | 查看、提额/上下线 | `channel.source.read` / `channel.account.online` | channel | 五态齐全 |
| P-OP-13 | `/admin/sp/finance` | PLATFORM | sp_no、settle_no、profit、status | 查看 | `finance.profit.read` | settle | 五态齐全 |
| P-OP-14 | `/admin/saas/tenants` | PLATFORM | tenant_no、name、type、status（六态）、plan、expire_at、overdue_days | 查看、转正、注销 | `saas.tenant.read`（P3-05 注册） | govern | 五态齐全 |
| P-OP-15 | `/admin/saas/bills` | PLATFORM | bill_no、tenant、period、amount、status、dispute_flag | 查看、出账重跑、争议处置 | `saas.bill.read`（P3-05 注册） | govern | 五态齐全 |
| P-OP-16 | `/admin/saas/renewals` | PLATFORM | tenant_no、expire_at、renewal_stage、risk_flag、result | 查看、推进、登记 | `saas.renewal.read`（P3-05 注册） | govern | 五态齐全 |
| P-SP-01 | `/partner/home` | SERVICE_PROVIDER | 商户数、交易额、分润、异常待处理 | 查看 | 首页读权限 | merchant/trade | 五态齐全 |
| P-SP-02 | `/partner/merchants` | SERVICE_PROVIDER | mch_no、mch_name、status、进件进度 | 代进件、审核、变更 | `merchant.profile.read/write` | merchant | 五态齐全 |
| P-SP-03 | `/partner/sources` | SERVICE_PROVIDER | source_no、channel、剩余额度、status | 查看 | `channel.source.read`（自归属） | channel | 五态齐全 |
| P-SP-04 | `/partner/route-view` | SERVICE_PROVIDER | 自己号源排序结果 | 查看 | `route.decision.read`（自归属） | route | 五态齐全 |
| P-SP-05 | `/partner/agents` | SERVICE_PROVIDER | 代理/推广员、邀请码、业绩 | 新增、停用 | `merchant.agent.write`（P3-05 注册） | merchant | 五态齐全 |
| P-SP-06 | `/partner/profit` | SERVICE_PROVIDER | 账单周期、分润金额、status | 查看、下钻 | `finance.profit.read`（自归属） | settle | 五态齐全 |
| P-SP-07 | `/partner/settlements` | SERVICE_PROVIDER | settle_no、net、status | 查看 | `finance.settlement.read`（自归属） | settle | 五态齐全 |
| P-SP-08 | `/partner/invoices` | SERVICE_PROVIDER | invoice_no、period、amount、status | 申请、查看 | `finance.invoice.write`（P3-05 注册） | settle | 五态齐全 |
| P-SP-09 | `/partner/tickets` | SERVICE_PROVIDER | ticket_no、type、status、首响时限 | 新建、回复 | `ticket.write`（P3-05 注册） | govern | 五态齐全 |
| P-SP-10 | `/partner/profile` | SERVICE_PROVIDER | sp_no、sp_name、contact、status | 编辑、提交审核 | `sp.profile.write`（P3-05 注册） | merchant | 五态齐全 |
| P-MC-01 | `/mch/home` | MERCHANT | 今日交易额、笔数、异常数、待结算 | 查看 | 首页读权限 | trade/settle | 五态齐全 |
| P-MC-02 | `/mch/trades` | MERCHANT（门店按授权） | pay_no、amount、status、支付方式、created_at | 查看、退款 | `trade.order.read` / `trade.refund.create` | trade | 五态齐全 |
| P-MC-03 | `/mch/refunds` | MERCHANT（门店按授权） | refund_no、原单号、amount、status | 发起、审核、查看 | `trade.refund.read/write` | reverse | 五态齐全 |
| P-MC-04 | `/mch/settlements` | MERCHANT | settle_no、net、status、arrival_time | 查看 | `finance.settlement.read` | settle | 五态齐全 |
| P-MC-05 | `/mch/recon` | MERCHANT | batch_no、period、diff_count、status | 查看、下载 | `finance.recon.read` | recon | 五态齐全 |
| P-MC-06 | `/mch/invoices` | MERCHANT | invoice_no、period、amount、status | 申请、下载 | `finance.invoice.write` | settle | 五态齐全 |
| P-MC-07 | `/mch/stores` | MERCHANT | store_no、name、status、address | 新增、编辑、停用 | `merchant.store.write` | merchant | 五态齐全 |
| P-MC-08 | `/mch/terminals` | MERCHANT（门店按授权） | terminal_no、store、device_type、status | 新增、解绑 | `merchant.terminal.write` | merchant | 五态齐全 |
| P-MC-09 | `/mch/apps` | MERCHANT | app_id、name、status、密钥末 4 位 | 创建、轮换、停用 | `merchant.app.write` | merchant | 五态齐全 |
| P-MC-10 | `/mch/staff` | MERCHANT | account、name、role、status | 新增、改角色、停用 | `merchant.staff.write` | identity/merchant | 五态齐全 |
| P-MC-11 | `/mch/help` | MERCHANT | ticket_no、type、status、updated_at | 新建、回复 | `ticket.write` | govern | 五态齐全 |
| P-MC-12 | `/mch/profile` | MERCHANT | mch_no、name、category、status | 编辑、提交变更 | `merchant.profile.write` | merchant | 五态齐全 |
| P-DM-01 | `/dm/home` | DIRECT_MERCHANT | 今日交易额、笔数、异常数 | 查看 | 首页读权限 | trade | 五态齐全 |
| P-DM-02 | `/dm/trades` | DIRECT_MERCHANT | pay_no、amount、status、created_at | 查看、退款 | `trade.order.read` / `trade.refund.create` | trade | 五态齐全 |
| P-DM-03 | `/dm/settlements` | DIRECT_MERCHANT | settle_no、net、status | 查看 | `finance.settlement.read` | settle | 五态齐全 |
| P-DM-04 | `/dm/apps` | DIRECT_MERCHANT | app_id、name、status | 创建、轮换 | `merchant.app.write` | merchant | 五态齐全 |
| P-DM-05 | `/dm/profile` | DIRECT_MERCHANT | mch_no、name、签约状态 | 编辑、提交审核 | `merchant.profile.write` | merchant | 五态齐全 |

### 4.5 收银台 5 页（后置，不纳入本期）

| pageId | 路由 | 数据域 | 关键字段 | 关键动作 | 状态 |
|---|---|---|---|---|---|
| P-CS-01 | `/cashier/pay` | 单笔订单 | amount、商品、支付方式 | 确认支付 | 后置 |
| P-CS-02 | `/cashier/result` | 单笔订单 | 支付结果、订单号、金额 | 查看、重试 | 后置 |
| P-CS-03 | `/cashier/refund` | 单笔订单 | 退款结果、退款单号、金额 | 查看 | 后置 |
| P-CS-04 | `/cashier/query` | 单笔订单 | 订单状态、金额、时间 | 查询 | 后置 |
| P-CS-05 | `/cashier/error` | 单笔订单 | 错误码、request_id、下一步动作 | 返回/重试 | 后置 |

### 4.6 阶段门禁 G10

| 判据 | 不通过的处理 |
|---|---|
| F10 版本/10 单元/依赖方向/page-registry/base 全通过 | 不进入联调 |
| F15 G1–G3 有书面确认，或联调只走 mock | 不得接生产后端 |
| 43 页注册表计数正确，无重复/缺失 | 不构建 |
| 四端登录/刷新/登出/`/me` 通过 | 不进入 P4 |
| 四端 dist 深链 200、资源 200、gzip 达标、无 sourcemap | 不发布 |

---
## 5. 第四阶段：全链路测试与部署（W26–W31，75 人天）

### 5.1 测试策略与覆盖

| 层 | 范围 | 目标 | 不通过的处理 |
|---|---|---|---|
| 单元测试 | 领域金额/尾差/费率/分账/限额/状态机/六态归一/幂等键 | 整体行覆盖 ≥70%，核心领域 ≥90% | 核心领域 <90% 阻断合并 |
| 契约测试 | 4 个适配器 SPI 录制回放、OpenAPI 快照、回调报文、模块契约 | 每个适配器 1 套；operation 字段门禁 0 缺失 | 契约快照变更未评审阻断 |
| 集成测试 | `pay-boot` + MySQL + Redis + RocketMQ（Testcontainers） | 主链 9 节点全通；23 条隔离全过 | 任一主链节点失败阻断 |
| 端到端 | 四端 43 页 + 开放 API + 沙箱 | 主流程逐条；每条 AC 有证据 | 主链失败阻断 |
| 安全 | Z1–Z14、越权、敏感字段、依赖漏洞、密钥 | 高危/严重 0；越权 404 同形 | 高危 0 容忍 |
| 性能 | 下单 P99 ≤800ms（不含渠道）；回调 P99 ≤200ms；对账 24h；容量校准 | 基准达标；退化 >10% 阻断 | 未达标不发布 |
| 故障注入 | 渠道全超时、MQ 中断、Redis 不可用、主库只读、风控超时、对账缺页、任务失败 | 7 项有记录；未知不判失败 | 状态机误终态阻断 |
| 兼容 | 浏览器/微信/H5、桌面/移动、弱网；收银设备不在本期 | 目标矩阵通过；关键页无断裂 | 主流程白屏阻断 |

**零容忍用例 Z1–Z14 必须每个 PR 跑**：金额浮点、幂等同键同参/异参、非法状态转移、横向/纵向越权、漏租户、渠道未知、成功码金额不符、余额恒等式、同角色复核、24h 自动终态越界、重复回调、关单前未查单。

### 5.2 任务总表

| 编号 | 任务项 | 负责人 | 工时 | 节点 | 前置 | 完成标志 | 校验要点 | 交付物 |
|---|---|---|---:|---|---|---|---|---|
| P4-01 | 测试计划与测试数据 | QA-Lead | 2 / 16h | W26 | P3-13 | 测试分层、AC 追溯、合成数据、独立租户前缀、可注入时钟齐备 | 每条 AC 有测试；无真实个人信息；时间场景不用 `sleep` | 测试计划、数据集、Z1–Z14 清单 |
| P4-02 | 单元测试补齐 | BE-A/B/C | 12 / 96h | W26–W28 | P4-01 | 核心领域 ≥90%，整体 ≥70%；Z1–Z14 全绿 | JaCoCo 报告；`mvn test` 退出码 0；核心领域逐项勾选 | 单测、覆盖率报告 |
| P4-03 | 契约与架构测试 | QA-Dev、BE-Lead | 5 / 40h | W27 | P4-02 | 适配器/OpenAPI/ArchUnit/错误码/权限码全绿 | SPI 录制回放；OpenAPI 快照；反向依赖用例失败 | 契约测试、架构报告 |
| P4-04 | 集成与联调测试 | QA-Dev、BE-B | 8 / 64h | W27–W28 | P4-03 | 下单→查单→退款→回调→对账主链全通 | Testcontainers 自动起停；失败日志含 request_id/模块；前后端/开放 API/渠道 mock 联调 | 集成报告、联调记录 |
| P4-05 | 功能测试与端到端 | QA-Lead、QA-Dev | 10 / 80h | W28–W29 | P4-04 | 四端 43 页 + 开放 API 主流程全绿；沙箱首笔成功 | 每条 AC 有截图/日志/request_id；关闭 Mock；43 页逐条 | E2E 报告、AC 证据包 |
| P4-06 | 安全与越权 | QA-Dev、SRE/安全 | 6 / 48h | W28 | P4-04 | Z1–Z14 通过；23 条隔离通过；AC-API-001～009 通过 | 高危/严重 0；越权 404 同形；响应签名可验；敏感字段扫描 0 | 安全报告、隔离证据 |
| P4-07 | 性能基线 | QA-Dev、DBA/Ops | 5 / 40h | W29 | P4-04 | 下单 P99 ≤800ms；回调 P99 ≤200ms；对账 24h；容量模型有实测值 | 压测报告；慢查询 0；分项指标可观测；退化 >10% 阻断 | 性能报告、容量模型 |
| P4-08 | 故障注入 | QA-Dev、DBA/Ops | 3 / 24h | W29 | P4-06 | 7 项演练有记录；未知不判失败 | 逐项执行；状态机不误终态；fail-closed 有错误码 | 演练记录、缺陷清单 |
| P4-09 | 兼容性测试 | QA-Dev、FE-Dev | 3 / 24h | W29 | P4-05 | 浏览器/微信/H5/分辨率/弱网矩阵通过；收银设备不在本期 | 矩阵逐项；弱网无白屏；四端无布局断裂 | 兼容报告 |
| P4-10 | 部署制品与六环境 | DBA/Ops | 8 / 64h | W29–W30 | P4-08 | Docker/Compose/systemd/宝塔/1Panel 可起；六环境配置齐备；Nginx 四端/接口/TLS/健康/备份可用 | 全新环境一键启动；四端深链 200；备份恢复通过 | 部署包、环境清单、Nginx 配置 |
| P4-11 | 可观测与告警 | DBA/Ops | 4 / 32h | W30 | P4-10 | 指标/日志/trace/告警/值班手册可用 | Prometheus 可抓；每条告警触发；手册可执行 | 监控配置、值班手册 |
| P4-12 | 发布、回滚、备份演练 | DBA/Ops、QA-Lead | 5 / 40h | W30–W31 | P4-11 | 灰度 5/20/50/100%；回滚 ≤30min；备份恢复通过 | 计时回滚；每档观察 30min；恢复到新库比对行数 | 发布记录、回滚报告 |
| P4-13 | 验收与移交 | PM/BA、QA-Lead | 3 / 24h | W31 | P4-12 | 上线检查单、验收报告、运维移交、遗留问题清单签字 | P0/P1 清零或书面豁免；遗留问题有责任人和期限 | 验收报告、移交清单 |
| P4-14 | 项目规则库终检 | QA-Lead、PM/BA | 1 / 8h | W31 | P4-13 | 全周期问题/缺陷/返工/门禁失败回填 `AI-项目规则.md` | P0/P1 逐项对应规则；每条有现象/原因/规避/校验；无模板占位 | 终检报告、规则库 |

**合计：75 人天。**

### 5.3 关键任务展开

#### P4-01 测试计划与数据

- 测试数据按租户前缀隔离：`t_test_001`、`t_test_002`；禁止使用生产姓名/手机号/身份证/银行卡。
- 时间：统一注入 `Clock`，禁止 `Thread.sleep` 等待状态；24h/30 天/90 天用可控时钟。
- AC 追溯：`FR-*` / `GWT-*` / `AC-*` 到任务、接口、页面、测试用例四列映射；缺一不可。
- 交付：测试计划、数据生成脚本、环境清理脚本、Z1–Z14 清单。

#### P4-02 单元测试

- 核心领域：金额/尾差、费率/分账、限额取严、六态归一、支付/退款/结算/对账状态机、幂等键、租户谓词。
- 覆盖目标：核心领域 ≥90%，整体 ≥70%；新增代码不得低于 70%。
- 必测边界：0、1 分、封顶、保底、尾差、并发扣减、重复提交、非法转移、未知渠道码。
- 验收：`mvn test` 0 退出；JaCoCo HTML 报告；核心领域逐项勾选；无 `@Disabled` 逃逸。

#### P4-03 契约与架构测试

- 4 个适配器各一套录制回放：微信、支付宝、银联/银行、数字人民币；禁止真实密钥入仓。
- OpenAPI 快照：345 路径/388 operation/428 schema；字段门禁逐 operation。
- ArchUnit：反向依赖、跨模块实现依赖、Controller→Mapper、渠道分支、金额类型、租户列。
- 验收：契约测试 0 失败；ArchUnit 违规用例必须让构建失败；错误码/权限码 0 缺失。

#### P4-04 集成与联调测试

主链 9 节点：

```text
下单 → 路由决策 → 渠道请求 → 回调/查单 → 支付成功
   → 退款/部分退 → 结算 → 对账 → 差异处置/调账
```

- Testcontainers 起 MySQL/Redis/RocketMQ；每个测试类独立 schema 或事务回滚。
- 前后端联调：四端登录、`/me`、43 页主流程；开放 API：签名、幂等、回调、错误码；渠道：mock/沙箱。
- 验收：主链用例逐条；失败日志含 `request_id`、模块名、错误码；容器自动清理；无手工前置。

#### P4-05 功能测试与端到端

- 四端 43 页逐页：入口、权限、字段、五态、主操作、错误提示、导出。
- 开放 API：沙箱商户首笔支付、查单、退款、回调验签、幂等、限流。
- 验收：每条 AC 有截图/日志/`request_id`；关闭 Mock；无“页面能开但接口 404”；E2E 失败可复现。

#### P4-06 安全与越权

- Z1–Z14 全跑；23 条隔离全跑；AC-API-001～009 全跑。
- 横向：A 查 B 返回 404 同形；纵向：服务商查成本字段不存在；前端隐藏不是权限，必须服务端拒绝。
- 敏感：卡号/证件号/密钥/验证码/完整手机号不入日志、不出响应；依赖漏洞扫描高危 0。
- 验收：安全报告逐项；越权响应耗时/结构同形；响应签名可验；无 `app_secret` 回显。

#### P4-07 性能基线

- 下单 P99 ≤800ms（不含渠道）；含渠道 ≤2s；回调 P99 ≤200ms；对账 24h 内完成。
- 压测场景：单接口基准、混合 70/20/10、峰值/拐点、长稳 2h；记录每环节分段耗时。
- 容量：按 `11 §3` 公式校准，未实测参数不得写对外 SLA；单表 >5000 万行触发分区/归档。
- 验收：压测报告、P99 断言、慢查询 0、连接池/GC 指标；退化 >10% 阻断发布。

#### P4-08 故障注入

7 项：渠道全超时、MQ 中断、Redis 不可用、主库只读、风控超时、对账缺页、任务失败。

- 期望：交易不误判失败；未知保持处理中；风控超时 fail-closed；对账可补文件/新建轮次；任务可重跑；告警触发。
- 验收：每项有操作、观察、恢复、结论；状态机无误终态；错误码明确；无静默成功。

#### P4-09 兼容性测试

- 浏览器：Chrome/Edge 最新两个大版本；微信内置浏览器；移动端 H5（iOS/Android 主流分辨率）。
- 弱网：3G/高延迟/丢包；首屏不白屏；五态有反馈；导出/下载有超时提示。
- 收银设备：本期不测（收银台后置）；POS 终端仅作为商户端设备管理数据，不测硬件。
- 验收：矩阵逐项；关键页无布局断裂；无横向滚动条；字体/金额不截断。

#### P4-10 部署制品与六环境

| 形态 | 入口 | 适用 | 关键检查 |
|---|---|---|---|
| Docker Compose | `deploy/docker` | dev/test/staging/单机 prod | 健康检查、卷、网络、日志 |
| systemd | `deploy/systemd` | 裸机/云主机 | 单元文件、JVM 参数、重启策略 |
| 宝塔 | `deploy/baota` | 运维习惯 | 反向代理、SSL、进程守护 |
| 1Panel | `deploy/1panel` | 容器化运维 | 应用商店/编排、备份 |

- 六环境：local/dev/test/staging/prod/sandbox；差异只在配置，镜像/脚本同一套。
- Nginx 基线：

```nginx
server {
    listen 443 ssl;
    http2 on;
    server_name pay.example.com;
    root /srv/pos-web;

    location /admin/   { try_files $uri $uri/ /admin/index.html; }
    location /partner/ { try_files $uri $uri/ /partner/index.html; }
    location /mch/     { try_files $uri $uri/ /mch/index.html; }
    location /dm/      { try_files $uri $uri/ /dm/index.html; }

    location /v1/ {
        proxy_pass http://pay-boot:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Request-Id $request_id;
    }
}
```

- 发布：上传 `releases/<前缀>-<时间戳>/` → 校验 → `ln -sfn` 原子切软链 → reload → 冒烟；回滚切回上一 release，目标 <10 秒（前端）/≤30 分钟（后端+数据）。
- 备份：MySQL 全量+binlog；MinIO 对账文件；配置/密钥分离；恢复演练到新库并比对行数。
- 验收：全新环境一键启动；四端深链 200；接口 200；TLS/健康检查/备份恢复通过。

#### P4-11 可观测与告警

- 指标：HTTP QPS/延迟/错误率、下单成功率、未知态占比、回调积压、Outbox 积压、余额恒等式、连接池、JVM、慢 SQL。
- 日志：业务/审计分流；traceId 全链路；保留期按合规（交易流水 24 个月、日志/对账单 5 年，不低于监管下限）。
- 告警：P0–P3 分级；每条有 runbook、责任人、升级路径；值班表。
- 验收：Prometheus 可抓；告警逐条触发；仪表盘可用；值班手册可执行。

#### P4-12 发布、回滚、备份演练

1. staging 全量迁移 + 双跑 + 回归。
2. 灰度 5% → 20% → 50% → 100%，每档观察 30 分钟；看错误率/P99/未知态/回调积压。
3. 回滚演练：镜像回滚、配置回滚、数据回滚（备份恢复）；计时。
4. 备份恢复：全量恢复到新库，比对表数/行数/关键金额。
- 验收：回滚 ≤30 分钟（数据恢复另计）；灰度每档有记录；恢复后恒等式通过。

#### P4-13 验收与移交

- 上线检查单：版本、迁移、配置、密钥、证书、Nginx、四端 dist、监控、告警、备份、回滚、值班。
- 验收报告：AC 逐条、P0/P1 清零或书面豁免、遗留问题责任人与期限。
- 移交：运维手册、故障手册、发布手册、账号权限清单、供应商联系人。
- 验收：验收人签字；移交材料签收；生产首日护航排班。

#### P4-14 项目规则库终检

- 把全周期问题、缺陷、返工、门禁失败、排期冲突回填 `AI-项目规则.md`。
- 检查：P0/P1 逐项对应规则；每条有现象/原因/规避/校验；模板占位清零；变更记录追加。
- 验收：规则库可作为下一个项目/下一批人开工前的必读清单。

### 5.4 上线检查清单（12 项）

1. 版本/commit/制品 SHA 一致；四端 `build-meta.json` 一致。
2. Flyway `validate` 通过；P0 清零；迁移脚本有回滚说明。
3. 六环境配置差异核对；无密钥入库；证书有效期 >30 天。
4. 四端 `dist` 的 `base` 正确；Nginx `root` + 软链 + `try_files` 生效。
5. 四端深链刷新 200；`/v1/` 反代 200；gzip 生效；无 `.map`。
6. 登录/刷新/登出/`/me` 真接口通过；四端 Cookie 不串号。
7. 下单→查单→退款→回调→对账沙箱主链通过；首笔真实小额已批准。
8. 23 条隔离、Z1–Z14、AC-API-001～009 通过。
9. 下单 P99/回调 P99/对账 24h 达标；容量模型有实测值。
10. 监控/告警/值班/runbook 就绪；P0/P1 告警可触发。
11. 备份/恢复演练通过；回滚演练 ≤30 分钟。
12. 上线检查单签字；遗留问题有责任人和期限；收银台后置不纳入本次上线。

### 5.5 阶段门禁 G4–G9

| 门禁 | 判据 | 不过的后果 |
|---|---|---|
| G4 测试入口 | P4-01 计划/数据/AC 追溯齐备 | 不开测 |
| G5 质量 | 单测/契约/集成/安全/性能达标；P0/P1 清零或豁免 | 不发布 |
| G6 功能 | 四端 43 页 + 开放 API 主链全绿；每条 AC 有证据 | 不验收 |
| G7 部署 | 六环境/四形态/深链/备份/回滚通过 | 不上线 |
| G8 上线 | 上线检查单签字；值班/告警就绪 | 不上线 |
| G9 规则沉淀 | 本阶段问题已入 `AI-项目规则.md`，每条有检查方法 | 阶段不关闭 |

---

## 6. 排期、团队与关键路径

### 6.1 团队配置

| 角色 | 人数 | 主要阶段 | 说明 |
|---|---:|---|---|
| PM/BA | 1 | 全周期 | 范围、验收、外部协调、变更 |
| BE-Lead | 1 | P1–P4 | 架构、契约、评审、P2-14 |
| BE-A/B/C | 3 | P2–P4 | 身份/交易/逆向、渠道/资金/对账、风控/接入/治理 |
| FE-Lead | 1 | P3–P4 | 工程、共享包、注册表、联调、构建 |
| FE-Dev-A/B/C/D | 4 | P3 | op/sp/mch/dm 四端 |
| QA-Lead/QA-Dev | 2 | P4（P1 起介入） | 测试策略、自动化、验收 |
| DBA/Ops | 1 | P1–P4 | 数据库、环境、CI/CD、部署、监控 |
| SRE/安全 | 0.5 | P1/P2/P4 | 可兼任，但安全评审不能省 |

### 6.2 甘特图（按 2026-12-07 启动）

```mermaid
gantt
    title POS-MiliPay 从零搭建排期
    dateFormat  YYYY-MM-DD
    axisFormat  %m-%d
    section 后端骨架
    P1 骨架（57人天）        :p1, 2026-12-07, 28d
    section 后端业务
    P2 业务模块（150人天）   :p2, 2027-01-04, 91d
    section 前端应用
    P3 前端与联调（74人天）  :p3, 2027-04-05, 56d
    section 测试部署
    P4 测试与部署（75人天）  :p4, 2027-05-31, 42d
    section 缓冲
    20% 缓冲（71人天）       :buf, 2027-07-05, 14d
```

> 日历遇法定节假日顺延；W31–W32 缓冲与收尾重叠，用于返工/外部联调/上线窗口。

### 6.3 关键路径

```text
P1-01 → P1-03 → P1-05 → P1-07 → P1-08
→ P2-01 → P2-02 → P2-03 → P2-07 → P2-08 → P2-10 → P2-11 → P2-14
→ P3-01 → P3-05 → P3-06/P3-08 → P3-12 → P3-13
→ P4-04 → P4-10 → P4-12 → P4-13
```

关键路径上的任何延迟直接推迟上线；非关键路径可并行，但不得突破 G2/G3/G10 门禁。

### 6.4 周计划（里程碑）

| 周次 | 里程碑 | 出口 |
|---|---|---|
| W1 | 版本/仓库/骨架启动 | P1-01/02/03 开始 |
| W4 | 骨架完成 | G1 |
| W5 | 身份模块 | P2-01 |
| W8 | 渠道/商户 | P2-02/03 |
| W10 | 路由/风控/接入 | P2-04/05/06 |
| W13 | 交易/退款/通知 | P2-07/08/09 |
| W15 | 结算 | P2-10 |
| W17 | 对账/治理/任务/OpenAPI | G2/G3 |
| W18 | 前端工程 | P3-01 |
| W20 | 四端骨架 + 注册表 | P3-04/05 |
| W23 | 四端 43 页 | P3-06～09 |
| W25 | 联调/构建 | G10 |
| W26 | 测试启动 | G4 |
| W29 | 功能/安全/性能 | G5/G6 |
| W31 | 部署/回滚/验收 | G7/G8 |
| W32 | 缓冲/上线窗口 | 上线 |

---
## 7. 追溯矩阵（需求 → 模块 → 表 → 页面 → 测试）

### 7.1 功能入口覆盖

| 一级入口 | 功能数 | P0 | 后端模块 | 前端页面 | 主要任务 |
|---|---:|---:|---|---|---|
| ① 渠道管理 | 9 | 7 | channel | P-OP-01/12 | P2-02、P3-06 |
| ② 服务商管理 | 6 | 2 | merchant/settle | P-OP-02/13、P-SP-05/06/07/10 | P2-03、P2-10、P3-07 |
| ③ 商户管理 | 5 | 3 | merchant/risk | P-OP-03/08、P-MC-07/08/09/12 | P2-03、P2-05、P3-08 |
| ④ 直连商户 | 1 | 0 | merchant | P-OP-04、P-DM-05 | P2-03、P3-09 |
| ⑤ 路由管理 | 3 | 2 | route | P-OP-05 | P2-04 |
| ⑥ 交易管理 | 8 | 5 | trade/reverse | P-OP-06、P-MC-02/03、P-DM-02 | P2-07、P2-08、P3-06/08/09 |
| ⑦ 财务对账 | 8 | 4 | settle/recon | P-OP-07/13、P-SP-06/07/08、P-MC-04/05/06 | P2-10、P2-11、P3-06/07/08 |
| ⑧ 系统管理 | 11 | 4 | identity/govern/risk/channel/notify | P-OP-08/09/10/11/14/15/16 | P2-01/05/09/12、P3-06 |
| ⑨ 进件 | 3 | 2 | merchant/identity | P-OP-03、P-SP-02、P-MC-12 | P2-01/03、P3-06/07/08 |

### 7.2 关键 AC 追溯

| AC | 断言 | 模块 | 测试层 | 证据 |
|---|---|---|---|---|
| AC-API-001～009 | 开放 API 签名/幂等/错误码/回调/限流 | access/trade | 契约+集成 | 契约报告、请求响应样例 |
| 隔离 23 条 | 跨租户/纵向/字段/轨迹 | 全模块 | 集成+安全 | 隔离测试报告 |
| Z1–Z14 | 金额/幂等/状态/越权/未知/恒等式/关单 | trade/reverse/settle/recon | 单测+集成 | 零容忍报告 |
| 主链 9 节点 | 下单→查单→退款→回调→对账 | trade/reverse/settle/recon | 集成+E2E | 主链证据包 |
| 页面 43 | 每页五态/权限/字段/主操作 | 四端 | E2E | 页面验收矩阵 |
| 资金恒等式 | 余额/流水/分录一致 | settle | 单测+集成 | 恒等式报告 |
| 对账 8 类差异 | 分类/归属/处置/终态 | recon | 集成+E2E | 对账报告 |
| F15 G1–G3 | 登录/刷新/`/me`/Cookie | identity/access | 联调 | 02 确认单 + 联调记录 |
| F13 预算 | gzip/深链/sourcemap/性能 | 前端 | 构建+性能 | 构建报告、Lighthouse |

### 7.3 代码/文档/任务三者一致

- 代码：`Controller/DTO` 契约、Flyway、权限码、错误码、指标名。
- 文档：`02/12` operation、`02/13` 错误码、`02/06` 权限码、`02/26` 表字段。
- 任务：任务卡编号、AC、证据目录、PR 链接。
- 三者任一不一致，按 `02/23 §13` 阻断推送；不得“代码改了文档后面补”。

---

## 8. 风险登记与应对

| 编号 | 风险 | 触发信号 | 影响 | 应对 | 负责人 |
|---|---|---|---|---|---|
| R-01 | 文档基线 40 vs 58 | `verify-doc-baseline.ps1` 返回 FAIL | 开工依据不可信 | 先修注册表/基线，再开工；G0 阻断 | PM/BA、DBA/Ops |
| R-02 | 26 号 P0 未清零 | 建表 `ERROR 1503`、索引列不存在 | 数据库无法建、返工 | P1-07 影子表/备份/回滚；P0 关闭才写业务 Flyway | DBA/Ops、BE-Lead |
| R-03 | `route_decision_log` 归属争议 | route 与 trade 都写 | 快照与订单不一致 | 归 trade 持有并同事务写；route 只返回 VO | BE-Lead |
| R-04 | settle/recon 回环 | 结算等对账、对账等结算 | 死锁/无法闭环 | 契约互读 + 事件回写；禁止实现互 import；批次状态机 | BE-B |
| R-05 | 商户↔渠道依赖缺口 | merchant 直接查 channel 表 | 边界破坏/拆模块失败 | 补 `ChannelQueryApi` 契约评审；只读契约 | BE-Lead |
| R-06 | 前端版本按 02 粗表写错 | Node20/Vite5/AntDV4/Pinia2 | 依赖装不上/构建失败 | 以 03/F10 为准；CI 校验版本；登记版本陷阱 | FE-Lead |
| R-07 | 48 页 vs 43 页 | 前端把收银台算进本期 | 范围膨胀/排期失真 | 43 页 + 5 后置；`apps/cashier` 不建 | PM/BA、FE-Lead |
| R-08 | F14 P0-1/P0-2 回潮 | 令牌进 sessionStorage；运行时 page-schema | XSS 放大/首屏 404 | HttpOnly Cookie；编译期 page-registry；代码扫描 | FE-Lead、SRE |
| R-09 | F15 G1–G3 未确认 | 登录/`/me`/Cookie 路径不明 | 无法联调/串号 | 联调前书面确认；未确认只 mock | BE-Lead、FE-Lead |
| R-10 | Nginx base/alias 配错 | 深链 404、资源 404 | 上线白屏 | `root` + 软链 + 每端 `try_files`；禁止 `alias`/`base:'./'` | DBA/Ops、FE-Lead |
| R-11 | 金额类型漂移 | `double/BigDecimal` 出现 | 对账不平 | ArchUnit/构建门禁；只 long 分；PayAmount 只展示 | BE-Lead、FE-Lead |
| R-12 | 租户谓词遗漏 | 拦截器计数上升 | 跨租户泄漏 | 显式谓词；缺谓词拒绝；23 条隔离回归 | BE-A、SRE |
| R-13 | 任务状态事后补 | 代码/任务卡不同批 | 进度失真 | `task-sync` 门禁；PR 同批回写 | PM/BA |
| R-14 | 排期依赖倒挂 | P3 早于 P2-14 | 前端空转 | 本清单 W18 起；每周依赖校验 | PM/BA |
| R-15 | 渠道未知态被误判失败 | 状态直接 `FAILED` | 资金/客诉 | 未知保持处理中；查单收敛；Z8 回归 | BE-A |
| R-16 | 划付自动化 | 定时任务直接划付 | 资金风险 | 划付永不自动；双人复核；T-03/T-04 只提醒/核对 | BE-B |
| R-17 | 收银台范围偷跑 | 出现 `apps/cashier` | 本期延期 | 需求变更单；架构评审；预算另立 | PM/BA |
| R-18 | 规则库变成摆设 | 问题只口头说 | 重复踩坑 | 当日入库；G9 阶段检查；P4-14 终检 | QA-Lead |

---

## 9. 项目规则沉淀（已写入 `AI-项目规则.md`）

> 规则库不是“注意事项合集”，每条必须有现象、原因、规避、校验。以下为首批 18 条；完整展开见 `D:\Projects\pos-milipay\AI-项目规则.md`。

| 编号 | 规则 | 校验方法 |
|---|---|---|
| R-001 | 文档基线不绿不开工 | `pwsh scripts/verify-doc-baseline.ps1` 退出 0；注册表与实际文件数一致 |
| R-002 | 26 号 P0 未清零不写业务 Flyway | P0 5 项逐项关闭记录；`ERROR 1503` 不再出现 |
| R-003 | `route_decision_log` 归 trade 单写，route 只返回 VO | ArchUnit：route 不写该表；下单快照同事务用例 |
| R-004 | settle/recon 禁止实现互调，走契约 + 事件 | 依赖图 0 环；结算/对账主链集成用例 |
| R-005 | merchant→channel 只走 `ChannelQueryApi`，不查表 | 契约评审记录；merchant 代码无 channel mapper |
| R-006 | 前端版本以 `03/F10` 为准 | `node -v`/`pnpm -v`/锁文件/CI |
| R-007 | 本期 43 页，收银台 5 页后置 | 页面注册表 43 条；构建/E2E/上线无 cashier |
| R-008 | 会话只走 HttpOnly Cookie；注册表编译期生成 | 代码扫描无 localStorage/sessionStorage/document.cookie；无 page-schema |
| R-009 | F15 G1–G3 未确认只许 mock | 联调确认单；生产构建 mock=false |
| R-010 | `base` 按端固定，Nginx 用 `root` + 软链 | 四端 dist 路径；深链 200；无 `alias` |
| R-011 | 金额只用 long 分，费率用 bp | 构建扫描无 `double/BigDecimal` 金额列 |
| R-012 | 租户 SQL 必须显式谓词，缺谓词拒绝 | 拦截器单测；23 条隔离；A 查 B 空 |
| R-013 | 任务状态与验证证据同批回写 | `task-sync` 门禁；PR 同批 |
| R-014 | 排期节点必须通过前置依赖校验，P3 不早于 P2-14 | 周排期检查；P3-01 前置完成 |
| R-015 | 未知渠道响应不判失败，保持处理中 | Z8；24h 自动终态只落忽略/登记 |
| R-016 | 划付永不自动，双人复核 | 代码扫描无自动划付；同角色复核拒绝 |
| R-017 | 收银台范围变更必须走需求变更单 | 仓库无 `apps/cashier`；上线清单不含收银台 |
| R-018 | 问题当日入库，G9/P4-14 检查 | `AI-项目规则.md` 增量；每条有现象/原因/规避/校验 |

---

## 10. 最终完成定义（Go / No-Go）

### 10.1 Go 条件

1. G0–G10 全部通过，或仅有书面豁免的 P2/P3 遗留。
2. P0/P1 缺陷清零；P2 遗留有责任人和期限。
3. 四端 43 页 + 开放 API 主链全绿；收银台未纳入。
4. P0 数据库缺陷清零；132 表基线可重建；Flyway `validate` 通过。
5. 单测核心 ≥90%、整体 ≥70%；Z1–Z14、23 条隔离、AC-API-001～009 全绿。
6. 下单 P99 ≤800ms、回调 P99 ≤200ms、对账 24h 达标；容量模型有实测值。
7. 六环境/四形态可部署；四端深链 200；备份/回滚演练通过。
8. 监控/告警/值班/runbook 就绪；上线检查单签字。
9. `AI-项目规则.md` 完成终检，R-001～R-018 有检查方法。
10. 验收报告、移交清单、遗留问题清单签字。

### 10.2 No-Go 条件（任一即停）

- P0 数据库缺陷未关闭，或 Flyway 不能从空库重建。
- 四端任一无法登录/刷新/登出；43 页主链有 P0/P1 阻断。
- 资金恒等式、幂等、越权、未知态任一零容忍用例失败。
- 生产构建含 mock、sourcemap、`base:'./'`、`alias` 或收银台。
- 无回滚方案/未演练；无值班/告警；P0/P1 缺陷无书面豁免。

---

## 附录 A：132 张业务表归属台账

> 归属以 `02/09 §3` 为权威，表名/字段以 `02/26` 为准；P0/P1 修复见 26 号校验报告。`pay-notify` 无自有表。

| 归属 | 数量 | 表 |
|---|---:|---|
| `pay-common` | 4 | T-01 `outbox_message`、T-02 `idempotency_record`、T-03 `dict_type`、T-04 `dict_item` |
| `pay-identity` | 15 | T-07 `user_session`、T-08 `user_device`、T-09 `identity_code`、T-10 `data_scope_rule`、T-11 `tenant_schema_version`、T-12 `sys_user`、T-13 `role`、T-14 `permission_code`、T-15 `role_permission`、T-16 `user_role`、T-17 `tenant_lease`、T-18 `sms_code`、T-20 `view_as_log`、T-21A `act_as_request`、T-131 `tenant_lifecycle` |
| `pay-channel` | 12 | T-22 `channel`、T-23 `channel_capability`、T-24 `channel_status_map`、T-25 `category`、T-26 `source`、T-27 `source_capacity`、T-28 `source_scene`、T-29 `source_appid`、T-30 `source_param`、T-31 `source_health`、T-32 `cost_version`、T-33 `channel_maintain_window` |
| `pay-merchant` | 24 | T-67 `sp_profile`、T-68 `sp_contract`、T-69 `sp_deposit`、T-70 `settlement_account`、T-71 `agent_relation`、T-72 `promoter`、T-73 `promoter_relation`、T-74 `profit_rule`、T-75 `mch_profile`、T-76 `material_version`、T-77 `mch_app`、T-78 `app_secret`、T-79 `rate_version`、T-80 `store`、T-81 `terminal`、T-82 `qr_code`、T-83 `applyment`、T-93 `webhook_endpoint`、T-94 `webhook_delivery`、T-122 `direct_profile`、T-123 `cashier_session`、T-124 `rate_confirm_doc`、T-125 `merchant_limit`、T-128 `mch_change` |
| `pay-route` | 3 | T-34 `route_rule`、T-35 `route_weight`、T-37 `degrade_switch` |
| `pay-risk` | 10 | T-84 `risk_rule`、T-85 `risk_list`、T-86 `risk_hit`、T-87 `risk_level`、T-88 `risk_inspection`、T-89 `aml_report`、T-90 `legal_hold`、T-91 `evidence_package`、T-92 `judicial_assist`、T-126 `disposition_record` |
| `pay-access` | 4 | T-95 `api_quota`、T-96 `quota_usage`、T-97 `api_log`、T-98 `open_api_version` |
| `pay-trade` | 6 | T-36 `route_decision_log`、T-38 `pay_order`、T-39 `pay_order_trace`、T-40 `order_attribution_snapshot`、T-41 `callback_record`、T-44 `abnormal_order` |
| `pay-reverse` | 4 | T-42 `refund_order`、T-43 `refund_order_trace`、T-45 `dispute_case`、T-46 `chargeback_case` |
| `pay-notify` | 0 | 无自有表；读 T-93/T-94，写 Outbox |
| `pay-settle` | 13 | T-47 `account`、T-48 `account_balance`、T-49 `account_flow`、T-50 `voucher`、T-51 `entry`、T-52 `split_order`、T-53 `split_receiver`、T-54 `profit_order`、T-55 `profit_bill`、T-56 `settle_order`、T-57 `payout_order`、T-58 `guarantee_flow`、T-59 `invoice` |
| `pay-recon` | 7 | T-60 `adjust_order`、T-61 `recon_batch`、T-62 `recon_detail`、T-63 `recon_summary`、T-64 `recon_diff`、T-65 `recon_file`、T-66 `price_tax_check` |
| `pay-govern` | 30 | T-05 `sys_config`、T-06 `config_version`、T-19 `login_log`、T-21 `act_as_log`、T-99 `saas_plan`、T-100 `saas_subscription`、T-101 `saas_usage`、T-102 `saas_bill`、T-103 `approval_order`、T-104 `approval_node`、T-105 `ticket`、T-106 `job_record`、T-107 `job_shard`、T-108 `alert_record`、T-109 `config_item`、T-110 `release_record`、T-111 `export_task`、T-112 `export_audit`、T-113 `op_log`、T-114 `access_log`、T-115 `destroy_record`、T-116 `announcement`、T-117 `rpt_trade_daily`、T-118 `rpt_profit_daily`、T-119 `rpt_recon_daily`、T-120 `rpt_tenant_daily`、T-121 `rpt_source_health`、T-127 `purge_progress`、T-129 `data_classification`、T-130 `saas_entitlement` |
| **合计** | **132** | 4 + 15 + 12 + 24 + 3 + 10 + 4 + 6 + 4 + 0 + 13 + 7 + 30 = 132 |

### A.1 26 号 P0 涉及表

| 表 | P0 |
|---|---|
| `pay_order` | 主键含 `created_at` 分区键 |
| `account_flow` | 主键/唯一键含 `created_at` |
| `recon_detail` | 分区列 `settle_date` 存在；补唯一键 |
| `api_log` | 主键含分区键 |
| `rpt_trade_daily` | 主键含分区键 |
| `chargeback_case` | 索引不得引用不存在的 `status` |
| `purge_progress` | 索引不得引用不存在的 `status` |
| `sp_contract` | `version` 业务列与乐观锁分离 |
| `profit_rule` | `version` 业务列与乐观锁分离 |

### A.2 26 号 P1 重点

- 统计口径：130/132 不可直接写“100%”；缺 `source_migration`、KYC/KYB、直连合单子单。
- SaaS：`saas_usage`/`saas_bill` 缺字段/状态/多版本；`tenant_lifecycle` 一租户一行与迁移记录冲突。
- 索引/唯一键：多表索引 >5；唯一键体系缺口；`webhook_delivery.delivery_no` 无唯一键。
- 安全：`sms_code` 无 `tenant_id`；`sp_profile.license_no` 明文；`settlement_account` 缺盲索引。
- 对账：`recon_diff.owner` NOT NULL 使 C6 空值阻断失效。

---

## 附录 B：38 项定时/运维任务

| 编号 | 任务 | 频率 | 分片/对象 | 失败处理 | 手工重跑 |
|---|---|---|---|---|---|
| T-01 | 结算单生成 | 日（日结后） | 账期+商户 | 告警+断点续跑 | 双人 |
| T-02 | 结算复核提醒 | 日 | 结算单号 | 重试 | 是 |
| T-03 | 划付执行提醒 | 日 | 划付单号 | 重试 | 是 |
| T-04 | 划付结果核对 | 每 2 小时 | 划付单号 | 告警（未知即人工） | 只读核对 |
| T-05 | 分润单生成 | 日 | 账期+服务商 | 告警 | 双人 |
| T-06 | 分润发放 | 日 | 分润单号 | 退避 3 次转人工 | 双人 |
| T-07 | 账户恒等式校验 | 每 30 分钟 | 时点 | P0 告警+阻断结算 | 只读 |
| T-08 | 价税巡检 | 日 | 单据号 | 差异入台账+阻断结算 | 是 |
| T-09 | 尾差台账汇总 | 日 | 账期 | 告警 | 是 |
| T-10 | 保证金流水核对 | 日 | 账期 | 告警 | 是 |
| T-11 | 渠道对账文件拉取 | 日（按渠道） | 渠道+账期 | 退避 3 次→人工上传 | 是 |
| T-12 | 对账首轮 | 日（文件到位后） | 渠道+账期+round=1 | 告警；不得原地重跑 | 新建轮次 |
| T-13 | 追平轮 | 日 | round=2 | 同上 | 新建轮次 |
| T-14 | 终轮 | 日 | round=3 | 同上 | 新建轮次 |
| T-15 | 差异归属检查 | 日 | 批次号 | 告警（owner 空缺>0） | 是 |
| T-16 | 差异超时自动终态 | 每小时 | 差异号 | 只落忽略/登记 | 幂等 |
| T-17 | 对账单生成与推送 | 日 | 租户+账期 | 重试 | 是 |
| T-18 | 未知态查单收敛 | 分钟级梯度 1/5/15/30/60 | 单号+轮次 | 进异常池 | 是 |
| T-19 | 处理中梯度查单 | 分钟级 | 单号+轮次 | 同上 | 是 |
| T-20 | 关单超时处置 | 每 10 分钟 | 单号 | 告警 | 是 |
| T-21 | 异常池巡检 | 每小时 | 池+时点 | 告警 | 是 |
| T-22 | 掉单扫描 | 日 | 账期 | 入差异 | 是 |
| T-23 | 分账结果查单 | 每 15 分钟 | 分账单号 | 转人工 | 是 |
| T-24 | 商户回调重投 | 9 阶退避 | event_id | 死信 | 是 |
| T-25 | 站内信补发 | 每 10 分钟 | 消息号 | 重试 3 次 | 是 |
| T-26 | 死信清理与提醒 | 日 | 死信号 | 告警 | 是 |
| T-27 | 通知积压告警 | 每 5 分钟 | 时点 | 告警 | 只读 |
| T-28 | 合同到期预警 | 日 | 30/7/1 天 | 告警 | 是 |
| T-29 | 证书到期预警 | 日 | 30/7/1 天 | 过期即拒请求 | 是 |
| T-30 | 密钥轮换倒计时 | 日 | 并存 7 天 | ≤3 天醒目 | 是 |
| T-31 | 场景回执到期提醒 | 日 | 到期前 30 天 | 告警 | 是 |
| T-32 | 号源额度预警 | 每小时 | 使用率 ≥80% | 告警 | 是 |
| T-33 | 欠费账龄与停机升档 | 日 | L0→L3 自动，L4 人工 | 停机分级 | 是 |
| T-34 | 巡检计划生成 | 日 | 定期+触发 | 告警 | 是 |
| T-35 | 会话与令牌过期清理 | 小时 | 不影响在线会话 | 重试 | 是 |
| T-36 | 日志归档 | 日 | 有保全登记则跳过 | 告警 | 是 |
| T-37 | 交易数据归档 | 月 | 分区级；Legal Hold 阻断 | 只补不删 | 是 |
| T-38 | 导出文件清理 | 日 | 过期链接失效 | 告警 | 是 |

---

## 附录 C：28 类状态机覆盖

| # | 单据/对象 | 状态序列（摘要） | 终态 | 归属 |
|---:|---|---|---|---|
| 1 | 进件申请 | 资料校验→渠道提交→待扫码→审核中→已开通/驳回→补件重提 | 已开通/驳回 | merchant |
| 2 | 商户生命周期 | 待开通→已开通→停用→注销中→已注销 | 已注销 | merchant |
| 3 | 服务商生命周期 | 启用→停用→清退 | 清退 | merchant |
| 4 | 合同 | 草稿→审批中→已生效→已到期→已续签/已终止 | 已终止 | merchant |
| 5 | 保证金 | 待缴→已缴→部分冻结→已抵扣→待退→已退 | 已退 | settle/merchant |
| 6 | 号源 | 未生效→已生效→预警→已停用→已下线 | 已下线 | channel |
| 7 | 路由规则 | 草稿→待生效→生效中→已失效 | 已失效 | route |
| 8 | 支付单 | 创建→处理中→成功/失败/关闭（部分/全额退款为叠加态） | 成功/失败/关闭 | trade |
| 9 | 退款单 | 申请→冻结→处理中→成功/失败/未知→人工 | 成功/失败/人工 | reverse |
| 10 | 分账单 | 待分账→分账中→已分账/失败/部分成功 | 已分账/失败/部分成功 | settle |
| 11 | 结算单 | 生成→复核→划付中→已划付/划付失败 | 已划付/划付失败 | settle |
| 12 | 分润单 | 生成→复核→待发放→已发放/部分发放 | 已发放/部分发放 | settle |
| 13 | 划付指令 | 待复核→已复核→执行中→成功/退票 | 成功/退票 | settle |
| 14 | 对账批次 | 已生成→比对中→已完成（有差异）→已关闭 | 已关闭 | recon |
| 15 | 差异单 | 待处置→已补单/已挂账/已销账/已忽略/已登记/已转人工→已关闭 | 已关闭 | recon |
| 16 | 调账凭证 | 待提交→审批中→已复核→已生效 | 已生效 | recon |
| 17 | 发票 | 申请→审核→开具→交付→已红冲/已作废 | 已红冲/已作废 | settle |
| 18 | 审批单 | 待提交→审批中→通过/驳回→已执行 | 已执行/驳回 | govern |
| 19 | 通知投递 | 待发送→发送中→已发送→死信 | 已发送/死信 | notify |
| 20 | 异常单 | 待处置→处置中→已补单/已确认/已忽略/已转出 | 已关闭 | trade |
| 21 | 提现 | 申请→审核→打款中→成功/退票（可重打） | 成功 | settle |
| 22 | 争议/拒付 | 受理→冻结→举证→裁定→结案 | 结案 | reverse |
| 23 | 工单 | 提交→受理→处理中→待补充→已解决→已关闭 | 已关闭 | govern |
| 24 | 应用 | 待启用→启用→停用→已删除（软删） | 已删除 | merchant |
| 25 | 密钥 | 生效→轮换中（新旧并存）→已失效 | 已失效 | merchant |
| 26 | 司法保全 | 已登记→保全中→已解除 | 已解除 | risk |
| 27 | 租户 | 试用→正式→欠费→冻结→注销；准入未通过为拒绝 | 注销 | govern |
| 28 | 套餐账单 | 采集→出账→待确认→已确认/争议中→已开票→已结清 | 已结清 | govern |

---
## 附录 D：54 项功能映射（需求 → 模块 → 页面 → 任务）

> 优先级按 `01/01 §11.2`；第 14、46 项为双优先级，按子能力分别落阶段。P0 条目 29 项（含双优先级中的 P0 子能力）。

| # | 功能 | 优先级 | 后端模块 | 前端页面 | 任务 |
|---:|---|---|---|---|---|
| 1 | 渠道列表、参数与启停 | P0 | channel | P-OP-01 | P2-02 |
| 2 | 号源五页签 | P0 | channel | P-OP-12 | P2-02 / P3-06 |
| 3 | 渠道能力矩阵 | P0 | channel | P-OP-01/12 | P2-02 |
| 4 | 状态码字典与映射治理 | P0 | channel | P-OP-01 | P2-02 |
| 5 | 通道商层管理 | P0 | channel | P-OP-01 | P2-02 |
| 6 | 间连/直连模式标签 | P0 | channel | P-OP-01 | P2-02 |
| 7 | 号源扩容/临时提额/80% 预警 | P1 | channel | P-OP-12 | P2-02 / P3-06 |
| 8 | AppID 台账 | P0 | channel | P-OP-12 | P2-02 |
| 9 | 场景开通三态与回执 | P1 | channel | P-OP-12 | P2-02 |
| 10 | 服务商档案/渠道/名下商户 | P0 | merchant | P-OP-02、P-SP-10 | P2-03 |
| 11 | 合同（模板/电子签/版本/到期） | P1 | merchant | P-OP-02、P-SP-10 | P2-03 |
| 12 | 保证金（缴/冻/抵/退/流水） | P1 | merchant/settle | P-OP-02、P-SP-10 | P2-03 / P2-10 |
| 13 | 下级代理与推广员（3 级硬约束） | P1 | merchant | P-SP-05 | P2-03 |
| 14 | 分润账单与发放 | P0 账单 / P1 发放 | settle | P-OP-13、P-SP-06 | P2-10 |
| 15 | 服务商健康度 | P2 | merchant | P-OP-02 | P2-03 |
| 16 | 间连商户档案/费率/门店/终端/码 | P0 | merchant | P-OP-03、P-MC-07/08 | P2-03 |
| 17 | 应用管理（密钥只写不读/回调/IP） | P0 | merchant | P-OP-09、P-MC-09 | P2-03 |
| 18 | 收款测试（签名/白名单/场景/限额） | P0 | merchant/access | P-MC-09 | P2-03 / P2-06 |
| 19 | 变更与注销（主体/账户/费率/清退/销毁） | P1 | merchant | P-MC-12 | P2-03 |
| 20 | 风险（等级/巡检/限额/处置） | P1 | risk/merchant | P-OP-08 | P2-05 |
| 21 | 直连商户与门店/直连商户号 | P2 | merchant | P-OP-04、P-DM-05 | P2-03 |
| 22 | 路由规则/权重/金额/类目/成本 | P0 | route | P-OP-05 | P2-04 |
| 23 | 故障自动切换 | P0 | route | P-OP-05 | P2-04 |
| 24 | 规则命中/死规则/冲突检测 | P1 | route | P-OP-05 | P2-04 |
| 25 | 交易流水/退款记录 | P0 | trade | P-OP-06、P-MC-02、P-DM-02 | P2-07 |
| 26 | 退款中心（部分/多次/可退基数/三段冻结） | P0 | reverse | P-OP-06、P-MC-03 | P2-08 |
| 27 | 预授权/冻结支付 | 预留 | trade | P-OP-06（预留） | P2-07（预留） |
| 28 | 异常订单/掉单补单/24h 自动终态 | P0 | trade | P-OP-06 | P2-07 |
| 29 | 状态流转轨迹（五字段/只增） | P0 | trade | P-OP-06、P-MC-02 | P2-07 |
| 30 | 分账记录/接收方 | P1 | settle | P-OP-06 | P2-10 |
| 31 | 关单/撤销（关单前查单） | P0 | trade | P-OP-06 | P2-07 |
| 32 | 风控拦截记录 | P1 | risk/trade | P-OP-08 | P2-05 |
| 33 | 渠道成本账单（平台可见） | P0 | recon/settle | P-OP-13 | P2-10 / P2-11 |
| 34 | 服务商分润结算/商户结算 | P0 | settle | P-OP-13、P-SP-06/07、P-MC-04 | P2-10 |
| 35 | 划付指令（草稿/复核/提交/回执） | P0 | settle | P-OP-07 | P2-10 |
| 36 | 对账差异 8 类/处置/24h | P0 | recon | P-OP-07 | P2-11 |
| 37 | 对账单下载（PDF/Excel/CSV） | P1 | recon/settle | P-MC-05 | P2-11 |
| 38 | 人工调账/冲正 | P1 | recon/settle | P-OP-07 | P2-11 |
| 39 | 发票/红冲/价税分离 | P1 | settle | P-SP-08、P-MC-06 | P2-10 |
| 40 | 价税巡检 | P1 | recon | P-OP-07 | P2-11 |
| 41 | 运营账号/角色/审计 | P0 | identity/govern | P-OP-11 | P2-01 / P2-12 |
| 42 | 类目/费率/限额/禁入 | P0 | channel/govern | P-OP-01 | P2-02 / P2-12 |
| 43 | 审批中心（7 类/会签/或签/阈值） | P1 | govern | P-OP-11 | P2-12 |
| 44 | 风控规则/公告/字典/参数 | P1 | risk/govern | P-OP-08/09 | P2-05 / P2-12 |
| 45 | 配置中心（分层/热更/留痕） | P1 | govern | P-OP-11 | P2-12 |
| 46 | 通知与消息中心 | P0 关键通知 / P1 全量 | notify/govern | 管理端/商户端通知 | P2-09 / P2-12 |
| 47 | 客服工单/争议拒付 | P1 | govern/reverse | P-OP-11、P-SP-09、P-MC-11 | P2-12 / P2-08 |
| 48 | 平台代操作/只看视角 | P1 | identity/govern | P-OP-11 | P2-01 |
| 49 | 发布与变更治理 | P1 | govern | P-OP-11 | P2-12 |
| 50 | 限额三层（L1/L2/L3 + 商户 L4） | P0 | risk/channel/merchant | P-OP-03/08/12 | P2-05 / P2-03 |
| 51 | 特性开关（租户/渠道/场景） | P1 | govern | P-OP-11 | P2-12 |
| 52 | 四类账号/七步进件/防重 | P0 | identity/merchant | P-OP-03/10/11 | P2-01 / P2-03 |
| 53 | 驳回补件/状态/AppID 写回/版本化 | P0 | merchant | P-OP-03、P-MC-09 | P2-03 |
| 54 | 商户自助进件（扫码/链接/OCR/进度） | P2 | merchant | P-SP-02 | P2-03（P2） |

---

## 附录 E：源文档索引与固定校验命令

### E.1 源文档

| 层 | 路径 | 用途 |
|---|---|---|
| 产品 | `开发文档-分层版\产品业务功能需求.md` | 21 章、范围、监管红线、54 项功能 |
| 业务 | `开发文档-分层版\01-产品业务层` | 17 份：范围/领域/数值/状态机/隔离/权限/错误码/页面/FRS |
| 后端 | `开发文档-分层版\02-技术实现层` | 22 份：09/10/12/13/14/15/16/17T/18T/20/21/22/23/24/25/26/27 |
| 前端 | `开发文档-分层版\03-前端技术层` | F10–F15 + README + 自检表；43 页、10 单元、版本、Nginx |
| 缺陷 | `数据库设计校验报告-26-全量表结构-2026-12-04.md` | 评级 C；P0 5/P1 12/P2 10；132 表台账 |
| 规则 | `AI-项目规则.md` | 项目事实、硬约束、R-001～R-018、已知坑、DoD |

### E.2 关键章节

- 后端：`02/09 §3` 模块表归属、`02/09 §4` 依赖方向、`02/10 §2.4` 版本、`02/12 §11` 接口族、`02/14 §8` Flyway、`02/21 §1–§2` 测试、`02/23 §3/§13` DoD/任务同步、`02/25` 38 任务、`02/26` 132 表、`02/27` 数据库规范。
- 前端：`03/F10 §2.4` 版本、`F10 §5.2` base、`F10 §7` 新端 8 步、`F10 §10` 页面注册表、`F11 §4` 数据流、`F12` 编码、`F13 §3/§6` Nginx/性能、`F15 §1` G1–G6。
- 业务：`01/04` 28 状态机、`01/08 §11` 页面矩阵、`01/08 §11.1` M14 13 页、`01/01 §11.2` 54 功能。

### E.3 固定命令

```powershell
# 文档基线（当前已知 40 vs 58，P1-02 必须修复；修好前 G0 不通过）
pwsh D:\Projects\pos-milipay\scripts\verify-doc-baseline.ps1

# 后端
mvn -B -T 1C clean verify
mvn -B -pl pay-kernel,pay-isolation -am test
mvn -B -pl pay-boot -Dspring.profiles.active=test spring-boot:run

# 前端
pnpm install --frozen-lockfile
pnpm -r lint
pnpm -r typecheck
pnpm -r test
pnpm -r build

# 数据库
mvn -pl pay-boot flyway:validate

# 关键静态检查
rg -n "localStorage|sessionStorage|document\.cookie" pay-web/apps pay-web/packages
rg -n "base:\s*['\"]\./" pay-web/apps
rg -n "page-schema" pay-web
rg -n "alias" deploy/nginx
```

> 说明：`rg` 不存在时用 `Select-String` 等价替换；检查结果必须进证据包，不以“我看过”代替。

---

## 附录 F：变更记录

| 日期 | 版本 | 变更 | 依据 |
|---|---|---|---|
| 2026-12-04 | v1.0 | 首版执行清单：四阶段、57/150/74/75 人天、356/427 总工时；132 表归属、43 页矩阵、28 状态机、38 任务、G0–G10、R-001～R-018；排期按依赖重排为 W1–W32 | 产品需求、01/02/03 分层文档、26 号校验报告 |

---

**本清单的最终解释顺序**：产品需求 → 01 业务规则 → 02 后端标准 → 03 前端标准 → 本清单。任何新增/变更先改上游文档与 `AI-项目规则.md`，再改本清单；禁止在任务卡里“临时发明”接口、表、权限码或页面。

