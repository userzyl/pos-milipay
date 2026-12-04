# P2-06 pay-access 接入层 证据（核心切片）

> 日期：2026-12-04
> 结论：**部分完成**。已落地开放接入域 4 张表数据层、签名规范化/HMAC、路径族与免签判定，12 个单测通过。
> 未完成且**不计为完成**：入口过滤器链（验签/限流/净化/响应签名/api_log）、配额（QPS/日配额）、helper 的 `POST ping`、`sign/verify`、`callback/test`、`fee/estimate`。
> 阻塞原因：`app_secret` 只存 `secret_cipher`，仓库尚无密钥加解密/KEK 服务；开放 API 验签不能在没有真实密钥来源时伪造实现。

## 1. 文档引用

| 文档/章节 | 用途 |
|---|---|
| `02-技术实现层/12-API契约与OpenAPI.md` §2.1/§3.1–§3.5/§9/§11 | Header 三件套、待签串顺序、5 分钟窗、响应签名、429+`80500002`、reset_at、六族前缀、helper 环境限制、试算复用 kernel |
| `02-技术实现层/20-安全设计与密钥规范.md` §4.2/§4.4 | `app_secret` 只写不读、密文+末4位、轮换 7 天、响应签名覆盖 4xx/5xx/429 |
| `02-技术实现层/26-全量数据库设计与表结构.md` §14 T-95～T-98 | 4 表字段、唯一键、日配额 UTC+8 口径、api_log 分区 |

## 2. 已交付

| 项 | 内容 |
|---|---|
| 数据层 | `ApiQuotaPO`/`QuotaUsagePO`/`ApiLogPO`/`OpenApiVersionPO` + 4 个 Mapper（平台库 P 类） |
| `SignatureCanonicalizer` | 请求/响应待签串固定顺序；HMAC-SHA256 Base64；常量时间比较；ISO-8601/epoch 时间窗；空 body SHA-256 |
| `PathFamily` | TRADE/QUERY/EXT/ASSIST/IDENTITY/BACKEND/UNREGISTERED；开放族签名判定；`GET /v1/helper/ping` 免签、POST 必须签；沙箱专属 helper 识别 |

测试：`./mvnw -B -pl pay-modules/pay-access -am test` → **12 个测试全绿**（含 HMAC 已知向量、篡改 body、时间偏移 6 分钟、未登记前缀）。

## 3. 阻塞项（需要决策）

| 编号 | 问题 | 为什么不能自行决定 | 建议 |
|---|---|---|---|
| D1 | `app_secret.secret_cipher` 的加解密服务归属与格式 | 涉及 KEK 托管、轮换与审计，属 20 §4 安全设计，不是接入层可临时发明 | 在 `pay-merchant` 或独立密钥服务实现 AES-256-GCM（KEK 环境变量），提供内部 `AppCredentialApi`；P2-06 只消费 |
| D2 | 跨模块读取应用（app_id/租户/IP 白名单/状态/sign_type）的契约 | 接入层不得直连商户表（项目规则 §4） | 扩展 `MerchantQueryApi` 或新增 `AppCredentialApi`（只读快照，不含密文） |
| D3 | 过滤器链与现有 `AuthGuardFilter`/`AccessLogFilter` 的顺序整合 | 现有后台会话链已占 `@Order(2)`；开放 API 验签要在鉴权前但可观测后 | 明确顺序：RequestContext → OpenApi 验签 → AuthGuard → AccessLog；统一 401/403/429 信封 |

在上述决策前继续写“验签过滤器”只能使用假密钥，违反 R-023（mock 不得写成真实实现），故停在此处。

## 4. 后续任务拆分（决策后）

1. `AppCredentialApi` 只读快照 + 密文解密（D1/D2）。
2. `OpenApiSignatureFilter`：验签、时间窗、nonce Redis 防重放、IP 白名单为空拒绝、未登记路径拒绝、生产禁用沙箱 helper。
3. 响应包装：对 4xx/5xx/429 统一签名，回显 `X-Key-Id`/`X-Nonce`。
4. 配额：QPS Redis 令牌桶/滑动窗口 + 日配额 `quota_usage` 原子累加，429 带 `X-RateLimit-*`/`Retry-After`/`reset_at`。
5. `api_log` 异步落库（不含 body），按 `trace_id` 可查。
6. helper：`POST /v1/helper/ping`、`sign/verify`、`callback/test`（仅沙箱）、`fee/estimate`（复用 `FeeCalculator`/`SplitAllocator`）。
7. 过滤器链单测 + 真实 3306 冒烟。
