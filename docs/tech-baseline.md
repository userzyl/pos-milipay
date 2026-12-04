# 技术栈与版本基线（P1-01）

> 锁定日期：2026-12-04
> 权威顺序：产品需求 → 01 业务规则 → 02 后端标准 → 03 前端标准 → 项目规则 → 本文件
> 本文件只登记"实际用什么版本、怎么验证、为什么偏离"，不另立技术选型。

## 1. 后端锁定（根 `pom.xml` 唯一锁点）

| 组件 | 基线 | 实际解析版本 | 验证命令 | 说明 |
|---|---|---|---|---|
| JDK | 21 LTS（Temurin） | 21.0.13+9 | `java -version` | 生产禁用 preview |
| Maven | 3.9.x | 3.9.16 | `mvn -v` | 已生成 Wrapper（`mvnw`，distribution 3.9.9） |
| Spring Boot | 3.2+ | **3.3.5** | `mvn -pl pay-boot dependency:tree` | 3.3 属 3.2+ 基线内 |
| Spring MVC | 随 Boot | 6.1.x | 同上 | 未引入 WebFlux |
| MyBatis-Plus | 3.5.x | 3.5.7 | 同上 | 禁用 ActiveRecord |
| MyBatis | 随 MP | 3.5.16 | 同上 | 由根 BOM 锁定 |
| MySQL Connector | 随 Boot | 8.3.0 | 同上 | 运行库 |
| Flyway | 随 Boot | 10.10.0（core + mysql） | 同上 | 当前**未启用**，见 P1-08 |
| MySQL Server（本地） | 8.0 | 8.4.9（3307） | `mysql -h127.0.0.1 -P3307 -uroot -e "select version()"` | 见 §4 偏差 D-02 |
| Redis（本地） | 7.x | **7.2.5**（Memurai 4.1.2，API 兼容） | `memurai-cli INFO server` | 见 §4 偏差 D-03/D-09 |
| springdoc | 2.5.0 | 2.5.0 | 同上 | OpenAPI 由注解生成 |
| ArchUnit | 1.3.0 | 1.3.0 | 同上 | 架构门禁 |
| JUnit / AssertJ | 随 Boot | 5.10.x / 3.25.x | 同上 | 单测 |

### 1.1 后端硬约束（已落门禁）

- 模块：1 个启动模块 + 12 个业务模块 + 5 个共享库；业务模块无 `@SpringBootApplication`、无独立端口、无独立 `application.yml`。
- 版本只在根 `pom.xml` 的 `dependencyManagement` 锁定；子模块不写版本。
- `pay-contracts` 不依赖 Spring/MyBatis；`pay-kernel` 不依赖 Spring/MyBatis/contracts。
- 金额只用 `long` 分；费率用 `int` bp；`pay-kernel` 禁止 `double/float/BigDecimal` 字段（ArchUnit）。
- 业务模块不得依赖 `pay-boot`（ArchUnit）。
- 包切片 0 环（ArchUnit）。

## 2. 前端锁定（P3 开工时生效，当前未初始化）

| 组件 | 锁定版本 | 状态 |
|---|---|---|
| Node.js | 22.13.0 | **已升级**：`D:\Project-environment\node-v22.13.0-win-x64`，用户 PATH 首位（见 D-04） |
| pnpm | 11.16.0 | 本机一致 |
| Vue / Vite / Pinia / antdv-next | 3.5.47 / 8.4.1 / 3.0.4 / 1.8.3 | 未安装（P3） |
| TypeScript / vue-tsc | 5.9.3 / 3.3.14 | 未安装（P3） |

前端禁止项保持项目规则：无 `package-lock.json`、无 `^/~`、无 `base:'./'`、无 `localStorage/sessionStorage` 令牌、无运行时 `page-schema`。

## 3. 已验证命令与结果（2026-12-04）

```bash
# 构建 + 单测 + 打包（99 个测试）
mvn -B -T 1C clean package
# 结果：BUILD SUCCESS；Tests run: 99, Failures: 0, Errors: 0

# Flyway（G1 固定命令；需先 mvn install 一次）
mvn -pl pay-boot flyway:validate
# 结果：Successfully validated 5 migrations

# 启动（local，五库）
java -jar pay-boot/target/pay-boot.jar --spring.profiles.active=local
# 结果：/actuator/health = UP，platform/tenant/summary/archive/sandbox 五个数据源均为 UP

# 统一信封
curl -s http://localhost:8080/v1/helper/ping
# {"code":"0","message":"OK","request_id":"...","data":{"status":"pong"},"trace_id":"..."}

curl -s -o /dev/null -w '%{http_code}' http://localhost:8080/v1/account/user
# 401

curl -s -X POST http://localhost:8080/v1/pay/unified -H 'Content-Type: application/json' -d '{}'
# 400，code=10100001，含 request_id/retryable/action/doc_url/trace_id

# OpenAPI / 指标
curl -s -o /dev/null -w '%{http_code}' http://localhost:8080/v3/api-docs   # 200
curl -s http://localhost:8080/actuator/prometheus | wc -l                  # 指标可抓

# 文档基线
powershell -NoProfile -File scripts/verify-doc-baseline.ps1 -Quiet
# PASS 52/52，exit 0
```

## 4. 偏差与冲突登记

| 编号 | 事项 | 采用 | 理由 / 影响 |
|---|---|---|---|
| D-01 | 清单 §1.4 写 `pay-shared/pay-contracts` 单模块；02/10 §2.1 写 11 个 `pay-*-api` 子模块 | **单模块 + 11 个包** | 与清单 §1.4、项目规则 §2 一致；减少 10 个空 POM。P2-14 契约收口时如 CI 需要按域独立版本，再拆 |
| D-02 | MySQL 基线 8.0，本机 8.4.9 | 本机 8.4.9 | Flyway 10 支持 8.4；生产仍按 8.0/8.4 统一小版本，上线前对齐 |
| D-03 | Redis 基线 7.x，原 5.0.14.1 | **已升级为 Memurai 4.1.2（API 7.2.5）** | Developer 版仅限开发、10 天自动停机；生产用授权 Redis 7 / Compose |
| D-04 | Node 基线 22.13.0，原 24.22.2 | **已升级并置 PATH 首位** | 保留 24 供回滚；`node -v` = 22.13.0 |
| D-09 | Redis 用 Memurai 而非官方 Windows 版 | 官方 Redis 不支持 Windows 服务 | 本机验证通过；生产不得用 Developer 版 |
| D-10 | 无 Docker，Compose 未实跑 | 本机无 Docker CLI/daemon | DDL 验证改用本机 MySQL 8.4.9；见 Q-13 |
| D-05 | 渠道六态：清单 P1-06 写作 `SUCCESS/PROCESSING/FAIL/CLOSED/UNKNOWN/REFUNDED`；02/13 §4、02/15 §5 写作 成功/失败/处理中/未知/接口错误/系统错误 | **采用 02/13/15**：`SUCCESS/FAILED/PROCESSING/UNKNOWN/INTERFACE_ERROR/SYSTEM_ERROR` | 上游优先；`CLOSED/REFUNDED` 是支付单业务态，不是渠道响应归类。见待确认 Q-03 |
| D-06 | 适配器依赖方向：02/10 写"适配器只依赖 SPI 与 common" | 当前 `pay-adapters` 依赖 `pay-kernel`（复用六态） | 六态在 P1-06 被要求收进 kernel；为避免两套枚举，暂由 adapters → kernel。P2 契约评审时决定是否把六态下沉到 SPI |
| D-07 | 未登录错误码：02/13 无"未登录"专用码 | 暂用 `70300004`（令牌缺失声明） | 见待确认 Q-04；不新增未登记码 |
| D-08 | Flyway 当前禁用 | `spring.autoconfigure.exclude` 排除 | P1-07/P1-08 未完成，禁止提前建业务表 |

## 5. 升级规则

1. 大版本（Spring Boot、MySQL、Redis、Node、Vue、Vite）单独评审，不与业务发版同批。
2. 所有版本变更先改本文件与根 `pom.xml`/根 `package.json`，再改代码。
3. 升级必须附：变更前后版本、回归命令、失败回滚方式、影响模块清单。
4. 出现"文档写 A、实际装 B"时，以本文件 + 实测命令为准，并在 §4 登记，不得口头处理。
