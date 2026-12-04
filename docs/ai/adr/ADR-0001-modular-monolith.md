# ADR-0001 架构形态：单体多模块（模块化单体）

- 状态：已采纳
- 日期：2026-12-03
- 关联：09 §3、10 §1.1/§2、22 §2/§6、24 §5

## 术语（先定性，再决策）

| 概念 | 判定要点 | 本项目 |
|---|---|---|
| 微服务 | 进程=部署边界；独立发布/扩缩容；进程间 HTTP/RPC；数据私有；注册发现+按服务路由；故障隔离 | **不是**：无注册中心、无服务发现、5 schema 共享一库 |
| 单体（模块化单体） | 1 个可部署单元、1 个进程；模块是编译期边界；进程内 Java 调用；共享事务管理器 | **是**（本 ADR 目标） |
| 单机 | 1 台主机、1 副本、无 HA、无灰度 | **不是**：仍多副本、保留灰度与主从切换 |

**分母约定**：本文与 09/10 所称"12 个业务模块"= **1 个接入模块 `pay-access` + 11 个业务模块**；`pay-access` 是 `pay-boot` 内的首个过滤器链，不是独立网关进程。

## 背景

平台后端最初按“12 个逻辑部署单元”描述，并保留 `pay-bootstrap` 聚合启动 + 12 个域 `unit-*` 应急启动的双形态。双形态带来三套成本：13 个启动类、12 段端口/配置、两套部署与验收口径；而实际业务量、团队规模与发布节奏并不需要按域独立进程。

## 决策

1. **唯一启动模块**：`pay-boot` 是唯一可启动、可发布、可扩缩容的进程，`PayApplication` 默认监听 8080。
2. **12 个业务模块（= 1 接入 + 11 业务）**：`pay-access`、`pay-identity`、`pay-channel`、`pay-merchant`、`pay-route`、`pay-trade`、`pay-reverse`、`pay-settle`、`pay-recon`、`pay-risk`、`pay-notify`、`pay-govern` 只作为 Maven 编译单元，由 `pay-boot` 装配。
3. **无独立启动**：业务模块不设 `<Domain>Application`、不设 `main`、不设独立端口、不设独立 `application.yml`；不再保留 `unit` profile。
4. **调用方式**：模块间同步调用走 `pay-contracts/pay-<domain>-api` 的 Java 接口；异步走模块 Outbox + 全应用单 Dispatcher + 进程内事件；跨库/外部才走 RocketMQ。禁止模块间 HTTP、Feign、RestTemplate 自调用。
5. **数据边界不变**：仍为 5 个 schema、12 个域的 130 张表；表归属、状态机归属、对外 OpenAPI 族前缀不变；禁止跨模块 JOIN、写表、共享事务。
6. **部署不变的部分**：仍是一个应用镜像、一套 Flyway、四交付形态（Compose/宝塔/原生/1Panel）、六环境（local/dev/test/staging/prod/sandbox）；灰度按租户分组。

## 后果

- 正向：启动类从 13 个降为 1 个；端口从 12 个降为 1 个；配置从 12 份降为 1 份；部署、监控、扩容、回滚都按一个应用处理；模块边界仍由 Maven 依赖与 ArchUnit 守护。
- 负向：单进程故障域变大，一个模块的 OOM/死循环会影响全部模块；通过模块级线程池、异常边界、只读降级与副本扩容缓解；不再承诺“单域独立扩缩容”。
- 约束：新增业务域只加 `pay-modules/pay-<domain>` 与 `pay-contracts/pay-<domain>-api`，不改启动形态；如未来确需拆进程，另立 ADR，不在本 ADR 上叠加“应急启动”。

## 被否决的方案

- **保留聚合 + 12 个应急启动类**：维护两套启动/端口/配置/验收，收益仅“理论上的单域隔离”，与实际运维能力不匹配。
- **直接拆成 12 个 Spring Boot 服务**：需要服务发现、配置中心、分布式事务、跨服务可观测，一期成本远高于收益。
- **按模块拆 12 个端口但共用一个进程**：端口不增加隔离能力，只增加配置与安全面。

## 验收

- `pay-boot` 启动后 8080 健康检查通过；代码库中不存在业务模块的 `@SpringBootApplication` 或 `main`。
- `grep` 无 `8081–8091`、`unit-*`、`AggregateApplication`、`/inner/*`、`services/pay-` 的现行口径（历史说明除外）。
- 模块依赖只允许 `pay-modules` → `pay-contracts` / `pay-common` / `pay-isolation` / `pay-adapters`；`pay-boot` → `pay-modules` 做装配。
