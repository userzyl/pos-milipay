---
name: ai-project-rules
description: POS-MiliPay 项目级规则：本仓库事实、硬约束、禁止项、已知坑与 DoD
scope: 单个项目生效；通用行为规则见 AI-全局规则.md
---

# AI 项目规则（POS-MiliPay）

> 本文件只写**这个项目特有的事实与约束**，不抄通用规则。
> 原则：能指到文件就别描述；能写命令就别写“大概”；没有的写“无”，不留空。
> 冲突：本文件 > 全局规则；但与法律/安全红线冲突时以红线为准，并在回复里指出。
> 维护：每个阶段出口（G9）检查一次；P4-14 终检；问题当天入库，不口头传递。

---

## 1 项目事实（AI 每次开工先读这段）

| 项 | 值 |
|---|---|
| 项目一句话 | 面向服务商、间连商户、直连商户、平台运营的单体多模块支付中台；统一接渠道，提供进件、路由、交易、退款、分账、结算、对账、风控、开放 API 与 SaaS 治理；平台不触碰客户资金 |
| 后端技术栈 | Java 21（Temurin）、Spring Boot 3.2+、Spring MVC、MyBatis-Plus 3.5.x、MySQL 8.0、Redis 7.x、RocketMQ 5.x、Flyway、MinIO、XXL-JOB、Nginx 1.24+ |
| 前端技术栈 | Node 22.13.0、pnpm 11.16.0、Turbo 2.11.13、TypeScript 5.9.3、Vue 3.5.47、Vite 8.4.1、Vue Router 4.6.5、Pinia 3.0.4、antdv-next 1.8.3、VueUse 14.4.0、Vitest 5.1.2、ESLint 10.16.0、Prettier 3.10.2 |
| 包管理器 | 后端 Maven Wrapper 3.9.x；前端只用 pnpm；**禁止 npm/yarn** |
| 构建命令 | 后端 `mvn -B -T 1C clean package`；前端 `pnpm -r build` |
| 测试命令 | 后端 `mvn -B test`；前端 `pnpm -r test`；契约/集成按 `02/21` |
| 启动命令 | 后端 `java -jar pay-boot/target/pay-boot.jar --spring.profiles.active=local`（8080）；前端 `pnpm dev:op` / `dev:sp` / `dev:mch` / `dev:dm`（5173–5176） |
| 数据库 | MySQL 8.0；本地 3307；5 个物理 schema 统一 `mili_pay_` 前缀：`mili_pay_platform`（资金真相，可写）、`mili_pay_tenant`（租户业务，可写）、`mili_pay_summary`（报表，只读）、`mili_pay_archive`（归档，只读）、`mili_pay_sandbox`（沙箱，隔离）；Flyway 目录仍按逻辑名 platform/tenant/... 分组；连接串不含密码 |
| 中间件 | Redis 7.x、RocketMQ 5.x、MinIO、XXL-JOB |
| 部署方式 | 四种形态共用同一个 `pay-boot` 镜像/同一套 Flyway：Docker Compose、systemd、宝塔、1Panel；Nginx 前置 |
| 环境 | `local/dev/test/staging/prod/sandbox` 六套；差异只在配置，镜像与脚本同一套；生产与 CI 的 JDK 发行版/主版本、MySQL 小版本尽量对齐 |
| 项目根 | `D:\Projects\pos-milipay` |
| 前端根 | `D:\Projects\pos-milipay\pay-web` |
| 主清单 | `D:\Projects\pos-milipay\POS-MiliPay-从零搭建全流程开发清单-2026-12-04.md` |

### 1.1 版本陷阱（已实测，不要再按旧表写）

| 组件 | 旧文档写法 | 实际采用 | 说明 |
|---|---|---|---|
| Node.js | `02/10 §2.4.2` 写 20 | **22.13.0** | 以 `03/F10 §2.4` 为准 |
| Vite | 5.x | **8.4.1** | 同上 |
| Ant Design Vue | 4.x | **antdv-next 1.8.3** | npm 只有 1.0.0–1.8.3，不存在 4.x |
| Pinia | 2.x | **3.0.4** | 与 dax-pay-ui 对齐；4.x 未验证 |
| 包管理 | `package-lock.json` | **pnpm + `pnpm-lock.yaml`** | `02/10 §2.4.3` 是旧口径 |

---

## 2 目录与分层

```text
pos-milipay/
├─ pay-boot/                 # 唯一启动模块，8080；全部 application*.yml
├─ pay-modules/              # 12 个业务模块：identity/channel/merchant/route/risk/access/
│                            # trade/reverse/notify/settle/recon/govern
├─ pay-shared/               # common / kernel / contracts / isolation / adapters
├─ pay-web/                  # apps/op,sp,mch,dm + packages/shared,request,access,ui
├─ db/flyway/                # platform/tenant/summary/archive/sandbox
├─ deploy/                   # docker/systemd/baota/1panel/nginx/config
├─ docs/                     # ADR、registry、验收证据
└─ scripts/                  # 文档基线、迁移、smoke、回滚
```

分层约定：`controller → service（接口）→ service.impl（事务边界）→ domain → repository → mapper`；Controller 不直接调 Mapper；事务只在 `service.impl`；跨模块只走 `pay-contracts` API 或进程内事件，禁止 import 对方实现、禁止直连对方库。

---

## 3 项目约束（比全局更严）

| 类别 | 约束 |
|---|---|
| 命名 | 模块 `pay-<domain>`；表 `snake_case`；Java `PascalCase/camelCase`；接口路径 `/v1/<族>/*`；权限码 `域.对象.动作` |
| 接口 | 成功信封 `{code:"0",message:"OK",request_id,data,trace_id}`；失败信封 `{code,message,request_id,retryable,action,doc_url}`；HTTP 状态与业务码分离；分页 `page/page_size`（1–100），响应 `{list,total,has_more}`（F15 G5 未确认前只做内部类型） |
| 日志 | SLF4J + Logback；业务日志与 `audit.json.log` 分离；字段含 `trace_id/request_id/tenant_id/user_id/module/action/result/elapsed_ms`；禁止卡号、证件号、密钥、验证码、完整手机号 |
| 配置 | `pay-boot/src/main/resources/application.yml` 放公共非敏感；`application-<profile>.yml` 放环境差异；密钥只走环境变量/KMS；`application-local.yml` 不入库 |
| 依赖 | 根 `pom.xml` 的 `dependencyManagement` 与前端根 `package.json` 唯一锁版本；禁止 `LATEST/RELEASE/*/^`；业务模块不得依赖其他模块实现 |
| 数据 | 表名 `snake_case`；金额 `BIGINT` 分；费率 `INT` bp；A/E 表必须有 `tenant_id`；唯一键首列 `tenant_id`（登记例外除外）；轨迹表只增不改；分区表主键/唯一键含分区键 |
| 权限 | 四端后台 HttpOnly Cookie；开放 API HMAC 签名；权限码注册；数据域五档；`view-as` 只读；越权 404 同形 |
| 测试 | JUnit 5 + Mockito + Testcontainers；前端 Vitest + @vue/test-utils + jsdom；核心领域覆盖率 ≥90%，整体 ≥70%；Z1–Z14 每 PR 必跑 |
| 前端 | Vue `<script setup lang="ts">`；禁止 `any`/`@ts-ignore`；金额只 `<PayAmount>`；状态只 `<PayStatusTag>`；敏感字段掩码；权限不足按钮不显示 |
| 注释 | 类/方法头写用途、关键参数、返回值/异常、重要约束；关键节点写行内/块注释：分支业务含义、事务/幂等/并发/锁/状态流转、外部调用的重试/降级/超时、金额/费率/分账口径、签名验签/权限/敏感数据、复杂 SQL/索引/租户过滤；解释"为什么"，不逐行复述；随代码同步更新 |
| 外部通道 | 支付宝/微信/短信/实名等按官方 SDK/API 真实实现（签名、参数、回调、错误码、重试、超时）；通过适配器/端口配置切换 sandbox/mock/prod；mock/sandbox 只用于测试联调，代码/配置/文档必须显式标注；不得把沙箱链路写成真实环境已验证 |
| 其他 | 时区 `Asia/Shanghai`；ID 生成用项目统一生成器；禁止 `double/float/BigDecimal` 金额；禁止运行时 `page-schema`；生产 sourcemap 关闭 |

---

## 4 本项目禁止项

- 不许直推 `main`；不许无任务号/需求号的提交。
- 不许在业务模块写 `@SpringBootApplication`、独立端口、独立 `application.yml`。
- 不许业务模块 import 另一个业务模块的 `service.impl/repository/mapper`；不许跨模块直连数据库。
- 不许在主干写 `if (channelCode...)` 渠道分支；渠道差异只在 `pay-adapters`。
- 不许用 `double/float/BigDecimal` 存金额或跨层传输；只准 `long` 分。
- 不许在 `pay-web` 里用 `localStorage/sessionStorage` 存令牌，或用 `document.cookie` 读会话。
- 不许前端解析 JWT 取权限；权限只从 `/me` 取。
- 不许权限不足的按钮“置灰”；必须不显示。
- 不许运行时拉 `page-schema`；页面注册表必须编译期生成。
- 不许 `base:'./'`；不许 Nginx 用 `alias` 叠加 `try_files`。
- 不许在 26 号 P0 未清零时写业务 Flyway。
- 不许把未知渠道响应当失败；未知保持处理中。
- 不许划付自动执行；划付必须双人复核。
- 不许改已执行的 Flyway 脚本；只能新增。
- 不许把收银台 5 页塞进本期；本期只建 43 页 PC 四端。
- 不许在任务完成后才补状态；状态与证据必须同批提交。

---

## 5 文档与记忆位置（SSOT）

| 内容 | 位置 |
|---|---|
| 产品需求 | `开发文档-分层版\产品业务功能需求.md` |
| 业务规则 | `开发文档-分层版\01-产品业务层` |
| 后端标准 | `开发文档-分层版\02-技术实现层` |
| 前端标准 | `开发文档-分层版\03-前端技术层` |
| 数据库缺陷 | `数据库设计校验报告-26-全量表结构-2026-12-04.md` |
| 全流程清单 | `POS-MiliPay-从零搭建全流程开发清单-2026-12-04.md` |
| 架构决策 | `docs/ai/adr/ADR-0001-modular-monolith.md` |
| 文档注册表 | `docs/registry/documents.json` |
| 验收证据 | `docs/evidence/phase1` … `phase4`（按阶段建） |
| 技术债 | `docs/ai/tech-debt.md`（第一次用到再建） |
| 变更记录 | 本文件 §8；重大变更另写 ADR |

**SSOT 顺序**：产品需求 → 01 业务规则 → 02 后端标准 → 03 前端标准 → 本文件 → 开发清单。任何冲突先改上游文档，再改本文件与清单；禁止在任务卡里临时发明接口、表、权限码、页面。

---

## 6 DoD 补充（全局 DoD 之外）

- [ ] 功能与 `07-x` 的 AC 逐条对齐，验收人签字。
- [ ] 注释覆盖关键逻辑：类/方法头有用途/参数/返回/异常/约束；分支、事务/幂等/锁、外部调用重试降级、金额费率分账、签名/权限/敏感数据、复杂 SQL/租户过滤有"为什么"注释，无逐行复述。
- [ ] 模拟/沙箱范围已标注：mock/sandbox 仅用于测试联调，真实外部实现按官方规范；文档区分"链路打通"与"真实环境验证"。
- [ ] 单测覆盖核心分支；Z1–Z14 通过；核心领域 ≥90%，整体 ≥70%。
- [ ] OpenAPI 已更新并通过字段门禁（4xx/5xx、schema、示例、权限码、幂等）。
- [ ] 错误码已注册；权限码已注册；`doc_url` 可查。
- [ ] 日志有 `trace_id` 且无敏感信息；资金/权限/配置/导出/代操作有审计。
- [ ] Flyway 脚本已评审；已执行脚本未被修改；有回滚说明。
- [ ] 监控指标已加；关键动作有指标/日志。
- [ ] 任务卡状态与验证证据同批回写。
- [ ] 评审记录结论 `pass`；资金/权限/隔离变更 ≥2 人（含一人非作者团队）。
- [ ] 结果验证报告含命令、退出码、日志、计数；九类跑偏已自查。

---

## 7 已知坑（只写会再踩的）

> 编号与开发清单 §9 对应；每条必须有“现象 / 原因 / 规避 / 校验”。新增问题直接追加，不删除历史。

| 编号 | 现象 | 原因 | 规避方式 | 校验方法 |
|---|---|---|---|---|
| R-001 | `verify-doc-baseline.ps1` 返回 `FAIL 文件数不一致：基线 40，实际 58`，exit 2 | 文档注册表只登记 40 份，实际 58 份 | 先修注册表/基线，再开工；不许用 `continue-on-error` 绕过 | 运行脚本退出 0；注册表与实际文件数一致 |
| R-002 | 建分区表报 `ERROR 1503`；`recon_detail` 无唯一键；索引引用不存在的 `status` | 5 张分区表主键不含分区键；唯一键漏分区键；`chargeback_case`/`purge_progress` 索引引用不存在的列；`sp_contract.version`/`profit_rule.version` 与乐观锁冲突 | P1-07 逐项修；影子表/备份/回滚；P0 清零才写业务 Flyway | 26 报告 P0 五项逐项关闭；`SHOW CREATE TABLE`；插入/查询验证 |
| R-003 | `route_decision_log` 被 route 和 trade 同时写，快照与订单不一致 | 归属未定；跨模块事务 | 归 `pay-trade` 持有并同事务写；`pay-route` 只返回 VO | ArchUnit/代码扫描：route 不写该表；下单快照同事务用例 |
| R-004 | 结算与对账互相等待，批次无法闭环 | settle/recon 同步互调，形成回环 | 契约互读 + 事件回写；禁止实现互 import；对账只新建轮次 | 依赖图 0 环；结算/对账主链集成用例 |
| R-005 | 商户绑定号源时越界查 channel 表 | `02/09` 未显式登记 merchant→channel 依赖 | 补 `ChannelQueryApi` 契约评审；只读契约 | 契约评审记录；merchant 代码不出现 channel mapper |
| R-006 | 按 `02/10` 粗表装 Node20/Vite5/AntDV4/Pinia2，依赖装不上或构建失败 | 前端版本旧表与 `03/F10` 冲突 | 以 `03/F10 §2.4` 为准；CI 校验 `node -v/pnpm -v`；锁文件 | `node -v`=22.13.0；`pnpm -v`=11.16.0；无 `package-lock.json` |
| R-007 | 前端把收银台 5 页算进本期，排期失真 | `01/08` 48 页含收银台，`03/F10` 本期不建 | 本期 43 页；收银台后置；`apps/cashier` 不建 | 页面注册表 43 条；构建/E2E/上线无 cashier |
| R-008 | 令牌放进 `sessionStorage`，或运行时拉 `page-schema`，首屏 404/XSS 放大 | F14 v1.0 的 P0-1/P0-2 未同步 | HttpOnly Cookie；编译期 `page-registry.ts`；代码扫描 | 无 localStorage/sessionStorage/document.cookie；无 page-schema |
| R-009 | 登录/刷新/`/me` 路径不明，四端 Cookie 串号 | F15 G1–G3 未书面确认 | 联调前由 02 维护方确认；未确认只 mock；Cookie 命名 `POS_<END>_SID`，`Path=/` | 确认单；四端同时登录不串号；生产 mock=false |
| R-010 | 深链刷新 404、资源 404 | `base:'./'` 或 Nginx `alias` 叠加 `try_files` | `base` 按端固定；Nginx `root /srv/pos-web` + releases 软链 + `try_files` | 四端深链 200；资源 200；无 `alias` |
| R-011 | 对账不平，金额出现小数/尾差 | 金额用 `double/BigDecimal`，或前端做金额乘除 | 只 `long` 分；费率 bp；前端只展示 `*_display`/`PayAmount` | 构建扫描；ArchUnit；对账恒等式 |
| R-012 | 跨租户读到别人数据 | SQL 漏 `tenant_id`，拦截器自动补全 | 显式谓词；缺谓词拒绝；不自动补全；23 条隔离回归 | 拦截器单测；跨租户 404 同形；A 查 B 空 |
| R-013 | 任务显示“已完成”，但没有证据 | 代码/任务卡不同批 | 状态与证据同批；`task-sync` 门禁 | PR 同批；证据包命令/退出码/日志齐全 |
| R-014 | 前端先开工，后端契约未收口，返工 | 计划稿 P3 早于 P2-14 | 本清单 P3 W18 起；每周依赖校验 | 周排期检查；P3-01 前置 P2-14 完成 |
| R-015 | 渠道未知响应被判失败，资金/客诉 | 状态机把未知归 `FAILED` | 未知保持 `PROCESSING`；查单收敛；Z8 | Z8 用例；24h 自动终态只落忽略/登记 |
| R-016 | 定时任务自动划付 | 把 T-03 提醒当执行 | 划付永不自动；双人复核；T-03/T-04 只提醒/核对 | 代码扫描无自动划付；同角色复核拒绝 |
| R-017 | 收银台范围偷跑，本期延期 | 需求未冻结 | 需求变更单；独立工程/预算；架构评审 | 仓库无 `apps/cashier`；上线清单不含收银台 |
| R-018 | 同类问题反复出现 | 问题只口头说，没入规则库 | 当日入库；G9 检查；P4-14 终检 | 本文件增量；每条有现象/原因/规避/校验 |
| R-019 | 启动报 `BeanDefinitionOverrideException: requestContextFilter`，应用起不来 | 自定义过滤器类名/Bean 名与 Spring Boot `WebMvcAutoConfiguration.requestContextFilter` 撞名 | 自定义过滤器显式命名，如 `@Component("payRequestContextFilter")` | `mvn -pl pay-boot test` 能加载上下文；启动后 `/actuator/health` = UP |
| R-020 | `verify-doc-baseline.ps1` 报解析错误或 `ConvertFrom-Json` 无效，退出 1/2 | PowerShell 5.1 默认按 ANSI 读无 BOM 的 UTF-8 中文，字符串引号被多字节字符吞掉 | 脚本存 UTF-8 BOM；所有 `Get-Content` 加 `-Encoding UTF8`；无 pwsh 的机器用 `powershell.exe -File` | `powershell -NoProfile -File scripts/verify-doc-baseline.ps1 -Quiet` 输出 `PASS 52/52` 且退出 0 |
| R-021 | Flyway 9 连 MySQL 8.4 报 unsupported database | Boot 3.2 默认 Flyway 9；本机 MySQL 8.4 | 用 Boot 3.3（Flyway 10.10 + `flyway-mysql`）；Flyway 仍只在 P1-07/P1-08 通过后启用 | `mvn -pl pay-boot dependency:tree` 显示 flyway-core/mysql 10.10.0；P1-08 前 `FlywayAutoConfiguration` 保持排除 |
| R-022 | 关键逻辑（状态机/金额/尾差/租户谓词/会话撤销/外部调用）无注释，后人只能从代码猜规则，改动易破坏资金或隔离约束 | 只追求"代码能跑"，把约束留在文档/口头 | 类/方法头写用途、参数、返回/异常、约束；分支/事务/幂等/锁/状态流转/重试降级/金额费率/签名权限/复杂 SQL/租户过滤写"为什么"；不逐行复述；随代码同步 | PR 自检勾选"注释覆盖关键逻辑"；抽查 `pay-kernel`/`pay-isolation`/`pay-boot`/适配器关键类 |
| R-023 | 为了"先跑通"把支付宝/微信/短信实现写成假接口，后续切生产全部重写 | 把沙箱/mock 当成实现标准 | 业务代码按官方 SDK/API 真实实现；用适配器/端口 + 配置切换 sandbox/mock/prod；mock 只替换传输/外部依赖，不改业务语义 | 代码评审看签名/参数/回调/错误码/重试是否符合官方文档；配置项含 mock/sandbox 标识；单测/沙箱测试可切生产适配器 |
| R-024 | 沙箱链路验证被写成"真实对接/生产可用"，对外交付失真 | 只看链路通，不看环境 | 进度表/README/对接说明逐项标"模拟/沙箱、链路已验证、真实对接未完成"；交付结论区分"链路打通"与"真实环境验证" | 抽查文档与任务卡；真实联调另立任务并附生产/沙箱环境证据 |

### 7.1 26 号 P0/P1 台账（防遗忘）

| 级别 | 内容 | 状态入口 |
|---|---|---|
| P0 | 5 张分区表主键不含分区键：`pay_order`、`account_flow`、`recon_detail`、`api_log`、`rpt_trade_daily` | P1-07 |
| P0 | `account_flow` 唯一键漏 `created_at` | P1-07 |
| P0 | `recon_detail` 分区列 `settle_date` 不存在；无唯一键 | P1-07 |
| P0 | `chargeback_case`、`purge_progress` 索引引用不存在的 `status` | P1-07 |
| P0 | `sp_contract.version`、`profit_rule.version` 与通用乐观锁冲突 | P1-07 |
| P1 | 130/132 统计口径；缺 `source_migration`、KYC/KYB、直连合单子单 | P1-07/P1-08 |
| P1 | `saas_usage`/`saas_bill` 缺字段/状态/多版本；`tenant_lifecycle` 一租户一行冲突 | P1-08/P2-12 |
| P1 | `recon_diff.owner` NOT NULL 使 C6 空值阻断失效 | P1-07/P2-11 |
| P1 | 多表索引 >5；唯一键体系缺口；`webhook_delivery.delivery_no` 无唯一键 | P1-08 |
| P1 | `sms_code` 无 `tenant_id`；`tenant_lifecycle` 与迁移记录冲突 | P1-07 |
| P1 | `settlement_account` 缺盲索引；`sp_profile.license_no` 明文 | P1-07 |

> 完整 132 表逐表台账见 `数据库设计校验报告-26-全量表结构-2026-12-04.md`；总体评级 C，不具备直接建表条件，P0 未清零不得开工业务表。

---

## 8 变更记录（只追加）

| 日期 | 改了什么 | 依据 |
|---|---|---|
| 2026-12-04 | 首次填实：项目事实、目录分层、18 条已知坑、26 号 P0/P1 台账、F15/F14/版本/页面口径 | 产品需求、01/02/03 分层文档、26 号校验报告、全流程开发清单 v1.0 |
| 2026-12-04 | 新增 R-019～R-021（过滤器 Bean 撞名、PowerShell UTF-8 读取、Flyway/MySQL 8.4 版本）；P1 骨架实测回填 | P1 实施证据（`docs/evidence/phase1/verification.md`） |
| 2026-12-04 | 新增注释规范与 R-022；DoD/进度自检增加"注释覆盖关键逻辑"；P2-01 代码按规范补齐 | 用户固定规范 |
| 2026-12-04 | 注释规范细化为"用途/参数/返回/异常/约束 + 关键节点原因"；新增 R-023（外部通道真实实现+适配器 + mock/sandbox 仅测试）与 R-024（沙箱不得写成真实对接） | 用户固定规范（两轮补充） |

---

## 9 问题登记模板（复制到 §7 追加）

```text
| R-0xx | 现象（可观察，不写“可能”） | 原因（根因，不写“疏忽”） | 规避（具体动作/命令/门禁） | 校验（命令/断言/证据） |
```

规则升级条件：同一问题出现第 2 次，必须升级为门禁或脚本；只写“注意”不算沉淀。每个阶段出口 G9 检查一次，P4-14 终检；规则库不过，阶段不关闭。
