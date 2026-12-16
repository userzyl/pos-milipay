# 12 API 契约与 OpenAPI

> 层级：技术层
> 定位：技术实现层规范化基线，自包含；业务口径以本套文档编号互指，不依赖外部文档。
> 验收：本文验收要点全项通过

> 边界：错误码分段规则见 13；权限点见 06；Webhook 投递的重试与死信见 25；开放 API 凭证与响应签名见 20 §4.4。

---

## 1. 契约总原则

| # | 原则 | 说明 |
|---|---|---|
| 1 | 契约先于实现 | OpenAPI 由注解生成并在 CI 校验；实现与契约不一致即构建失败 |
| 2 | 金额一律整数分 | 请求/响应/回调全链路 `long`；禁止小数与浮点 |
| 3 | 时间一律 ISO-8601 带时区 | `2026-11-26T10:00:00+08:00`；不接受无时区字符串 |
| 4 | 枚举一律短字符串 | 禁止数字魔法值（05 R5） |
| 5 | 错误必须可编程 | 每个错误码含"域/类型/可重试性"，商户可据此决定重试、换方式或找客服 |
| 6 | 幂等必须显式 | 客户端提供幂等键；服务端返回首次结果 |
| 7 | 字段白名单在服务端 | 按角色裁剪后再序列化（05 §9） |
| 8 | 不向后兼容的变更必须新版本 | 见 §7 |

---

## 2. 通用请求结构

### 2.1 Header

| Header | 必填 | 说明 |
|---|---|---|
| `Authorization` | 是 | `Bearer <token>`（四端，接入层→模块段；浏览器段经 HttpOnly Cookie 承载、`pay-access` 校验后注入，见 06 §3.4 / 20 §8）或 `Signature`（开放 API） |
| `X-Request-Id` | 是 | 客户端生成的请求唯一标识，用于排障与日志关联 |
| `X-Tenant-Id` | **否** | **服务端忽略此值**；归属只由令牌决定（05 律五 / 06 §3.2） |
| `X-Signature` / `X-Timestamp` / `X-Nonce` | 开放 API 必填 | 请求签名三件套 |
| `X-App-Id` | 开放 API 必填 | 应用标识 |
| `X-Sign-Type` | 否 | `HMAC_SHA256`（默认，本期唯一开放值）；`RSA2`（扩展位，本期不启用） |
| `Idempotency-Key` | 下单/退款/分账必填 | 幂等键（见 §4） |
| `Content-Type` | 是 | `application/json; charset=utf-8` |

**响应签名 Header**（开放 API 全量返回，含 4xx/5xx、限流与错误信封；唯一例外是 `GET /v1/helper/ping` 免签探活）：

| Header | 必填 | 说明 |
|---|---|---|
| `X-Response-Signature` | 是 | 平台响应签名；客户端必须验 |
| `X-Response-Signature-Alg` | 是 | `HMAC_SHA256`（本期唯一开放值）/ `RSA2`（扩展位，本期不启用） |
| `X-Response-Timestamp` | 是 | 响应签名时间，ISO-8601 带时区 |
| `X-Key-Id` | 是 | 签名密钥标识；轮换期用于选旧/新密钥 |

> 请求头与响应头都叫“签名”，但方向不同：请求 `X-Signature` 是商户签给平台，响应 `X-Response-Signature` 是平台签给商户。客户端只读响应头中的 `X-Response-*`，不要拿请求头的值当响应签名。

### 2.2 Body 通用字段

| 字段 | 类型 | 说明 |
|---|---|---|
| `out_trade_no` | string(64) | 商户业务单号；与商户构成幂等键 |
| `amount` | int64 | 金额（分），> 0，≤ 平台单笔上限 |
| `currency` | string(3) | 默认 `CNY` |
| `scene` | enum | 10 个可开通场景之一（见 07-1 §5.3） |
| `subject` / `body` | string(128) | 商品标题/描述，敏感词过滤 |
| `notify_url` | string(url) | 可选；为空用应用默认回调 |
| `attach` | string(512) | 商户自定义透传，原样回传 |

### 2.3 响应结构（统一信封）

```json
{
  "code": "0",
  "message": "OK",
  "request_id": "req_20261126_0001",
  "data": { },
  "trace_id": "tr_xxx"
}
```

| 字段 | 说明 |
|---|---|
| `code` | `"0"` 成功；非 0 为业务/系统错误码（见 13） |
| `message` | 面向人的简短说明；**不得包含渠道原文与内部细节**（商户侧）。**例外**：进件单的驳回原因属业务字段（`channel_reject_reason` / `platform_explain`，26 T-83），随进件单查询接口的 `data` 返回，不受本约束——单据字段可含渠道原文，错误信封不可 |
| `data` | 业务数据；按角色裁剪 |
| `trace_id` | 服务端生成的链路 ID，商户报障时提供 |

**响应体不新增签名字段**：开放 API 的响应签名只放 Header（§3.4），不改变统一信封。这样老客户端忽略新头即可继续工作，新客户端按头验签；失败响应（4xx/5xx/429）同样带签名，不能只签 200。

**HTTP 状态码与业务码分离**：HTTP 表达传输语义（200/400/401/403/404/429/500/503），业务码表达业务语义。**不允许用 200 + 业务失败码**这种"全 200"设计掩盖传输错误。

---

## 3. 开放 API 签名

### 3.1 请求签名

| 项 | 规则 |
|---|---|
| 待签串 | `app_id + timestamp + nonce + method + path + sha256(body)` 按固定顺序拼接，顺序不得重排 |
| 算法 | `HMAC_SHA256` 默认且本期唯一开放；RSA2 用商户私钥签名、平台用商户公钥验签（扩展位，本期不启用） |
| 时间窗 | 请求时间与服务器偏差 ≤ 5 分钟 |
| 重放 | `nonce` 在时间窗内不可重复（Redis 记录 TTL=窗口） |
| IP | 必须在应用白名单内；**白名单为空即拒绝**（07-5 §3.1 第 3 项） |
| 验签失败 | `10300001`（不可重试） |

**待签串纪律**：`path` 含查询串；`body` 按原始字节做 SHA-256 后再参与拼接；字段名与值都不做 URL 编码二次加工；空 body 用空串的 SHA-256。商户 SDK 必须用同一套规范化，不能各自“看起来一样”。

### 3.2 请求签名 Header

| Header | 必填 | 说明 |
|---|---|---|
| `X-Signature` | 是 | 签名字符串；HMAC 为 Base64，RSA2 为 Base64 |
| `X-Timestamp` | 是 | 请求签名时间，ISO-8601 带时区 |
| `X-Nonce` | 是 | 32 位随机串，时间窗内唯一 |
| `X-App-Id` | 是 | 应用标识 |
| `X-Sign-Type` | 否 | 缺省 `HMAC_SHA256`（本期唯一开放值）；`RSA2` 扩展位，本期不启用 |

### 3.3 签名方式

| `sign_type` | 请求签名 | 响应签名 | 回调签名 | 适用 |
|---|---|---|---|---|
| `HMAC_SHA256` | `app_secret` HMAC | `app_secret` HMAC | 同左 | 默认；现有商户与自建系统 |
| `RSA2` | 商户私钥签名，平台用商户公钥验 | 平台私钥签名，商户用平台公钥验 | 同响应 | 扩展位，本期不启用 |

`sign_type` 是应用级配置，创建后变更需二次确认；平台不接受客户端在请求里临时降级算法。应用未启用 RSA2 却传 `X-Sign-Type: RSA2`，返回 `10300003`。

### 3.4 响应签名

| 项 | 规则 |
|---|---|
| 触发范围 | 所有开放 API 响应，含 4xx/5xx、429、错误信封；唯一例外：`GET /v1/helper/ping` 免签探活，响应不签且只返回网络信息；回调不属于本节，见 §6 |
| 算法 | 默认 `HMAC_SHA256`，密钥同 `app_secret`；RSA2 用平台私钥签名、商户用平台公钥验签（扩展位，本期不启用） |
| 待签串 | `app_id + timestamp + nonce + status + sha256(body)` 按固定顺序拼接，顺序不得重排 |
| 变量口径 | `timestamp` 取 `X-Response-Timestamp` **原样字符串**；`nonce` 回显请求 `X-Nonce`；`status` 为 HTTP 状态码；`body` 为原始响应体字节 |
| 响应头 | `X-Response-Signature`、`X-Response-Signature-Alg`、`X-Response-Timestamp`、`X-Key-Id` |
| 验签失败 | 商户必须拒绝该响应，按 `request_id` 报障；不得把未验签的响应当作成功 |
| 轮换 | `X-Key-Id` 标识当前密钥；7 天内新旧密钥均可验，第 8 天旧密钥失效 |
| 兼容 | 老客户端忽略响应头；新客户端必须验；服务端不因客户端不验而拒发 |

**为什么响应也签**：只验请求只能证明“平台收到了谁”，不能证明“商户收到的响应来自平台”。TLS 之外再加一层签名，才能防网关篡改、防代理注入、防错误页伪装。

### 3.5 验签失败与错误

| 场景 | 返回 | 商户动作 |
|---|---|---|
| 签名不匹配、时间偏移、nonce 重放 | `10300001` | 不重试；查密钥、时间、nonce、body |
| `sign_type` 与应用配置不一致 | `10300003` | 改回应用配置的算法或联系平台启用 |
| 响应验签失败（商户侧） | 商户自行拒绝，不回传平台 | 记录 `request_id`，报障并重查 |

---

## 4. 幂等

| 接口 | 幂等键 | 同键同参 | 同键异参 |
|---|---|---|---|
| 下单 | `out_trade_no + 商户` | 返回**首次结果快照** | `10200008` |
| 退款 | `out_refund_no + 商户` | 返回首次结果 | `20200001` |
| 分账 | `out_split_no` | 返回首次结果 | 冲突 |
| 关单 | `out_trade_no + 关单动作` | 返回首次结果 | 冲突 |
| 查询类 | 无（幂等天然） | — | — |

**三条铁律**：

1. **返回首次结果快照，不是当前最新状态**。返回最新状态会让商户按其本地状态机再推进一次（重复发货）。
2. 幂等键是"单号 + 商户"组合，不同商户可用相同单号。
3. 幂等记录保留期 ≥ 24 小时；超期后同号视为新请求（须在接入文档明确告知）。

---

## 5. 错误响应与可编程处理

```json
{
  "code": "10200003",
  "message": "余额不足",
  "request_id": "req_...",
  "retryable": false,
  "action": "SWITCH_PAYMENT_METHOD",
  "doc_url": "https://.../errors/10200003"
}
```

| 字段 | 取值 | 商户用法 |
|---|---|---|
| `retryable` | true / false | 决定是否自动重试 |
| `action` | `RETRY` / `SWITCH_PAYMENT_METHOD` / `CONTACT_SUPPORT` / `NONE` | 决定下一步动作 |
| `doc_url` | URL | 处置建议（每个码必须可查，13 §3） |

**禁止**：同一错误码在不同接口返回不同含义；废弃码复用；只给文案不给码。

---

## 6. 回调（Webhook）契约

### 6.1 回调报文

| 字段 | 说明 |
|---|---|
| `event_type` | `payment.success` / `payment.failed` / `refund.success` / `split.result` 等 |
| `event_id` | 事件唯一 ID，**重发时不变** |
| `occurred_at` | 事件发生时间（不是重发时间） |
| `data` | 业务对象快照（与查询接口同结构） |
| `signature` | 平台签名，商户必须验签 |
| `key_id` | 可选；签名密钥标识，轮换期用于选旧/新公钥 |

### 6.2 商户应答

| 应答 | 平台行为 |
|---|---|
| HTTP 200 且 body 含 `"code":"0"` | 视为成功，停止投递 |
| 其他（非 200、超时、body 非 0） | 视为失败，按 9 阶退避重投 |

### 6.3 投递纪律

| 项 | 规则 |
|---|---|
| 退避 | 9 阶（秒级 → 分钟级 → 小时级），总窗口约 9 小时 44 分（00 §8），窗口耗尽进死信 |
| 重发语义 | **同一条通知的重发**，不是"最新状态的新通知"（07-5 §3.2） |
| 幂等 | 商户必须按 `event_id` 去重 |
| 死信 | 窗口耗尽进死信，可查、可手工重发（记录操作人） |
| 积压 | 积压超阈值告警 |

**为什么不能发"最新状态"**：首次通知是"处理中"，一小时后状态变成功，若重发时发"成功"，商户会把它当成第二次事件处理，可能重复发货。

---

## 7. 版本与兼容

| 变更类型 | 处理 |
|---|---|
| 新增可选字段 | 兼容，不发版 |
| 新增枚举值 | 兼容（商户必须容忍未知枚举），文档标注 |
| 字段语义变更 | **不兼容**，新版本路径 |
| 删除字段 / 改必填 | **不兼容**，新版本路径 |
| 错误码新增 | 兼容（商户必须容忍未知码，按 `retryable` 兜底） |
| 路径版本 | `/v1/`、`/v2/`；旧版至少保留 6 个月并提前 90 天通知 |

**商户侧契约义务（写进接入文档）**：忽略未知字段；容忍未知枚举；按 `retryable` 而非文案决定重试。

---

## 8. 分页、批量与导出

| 场景 | 规则 |
|---|---|
| 列表分页 | `page` + `page_size`（默认 20，上限 100）；返回 `total` 与 `has_more` |
| 大结果集 | 游标分页（`cursor`），避免深分页 |
| 批量 | 单批 ≤ 100 条；返回逐条结果，不允许整批失败 |
| 导出 | 异步任务：提交 → 轮询/通知 → 下载短签名 URL；文件名含租户与时间；水印 |

---

## 9. 限流与配额响应

**两类限制语义不同，响应必须能区分**：

| 类型 | 含义 | 表 | 重置属性 | 超限码 |
|---|---|---|---|---|
| QPS 限流 | 瞬时速率 | `api_quota.qps` / `burst` | 秒级自动恢复 | `429` + `80500002` |
| 日配额 | 当日累计调用量 | `api_quota.daily_limit` + `quota_usage.used` | 按自然日边界 | `429` + `80500002` + `reset_at` |

**响应 Header**：

| Header | 说明 |
|---|---|
| `X-RateLimit-Limit` | 当前窗口配额（QPS 类为每秒上限，日配额类为当日上限） |
| `X-RateLimit-Remaining` | 剩余 |
| `X-RateLimit-Reset` | 当前窗口重置时间（epoch 秒） |
| `Retry-After` | 建议重试秒数（429/503 时） |

**日配额超限必须给 `reset_at`**（需求 `产品业务功能说明 §13.4`「超限拒绝并给重置时间」）：

```json
{
  "code": "80500002",
  "message": "今日调用配额已用尽",
  "data": {
    "quota_type": "DAILY",
    "daily_limit": 10000,
    "used": 10000,
    "reset_at": "2026-12-05T00:00:00+08:00"
  },
  "trace_id": "..."
}
```

| 规则 | 内容 |
|---|---|
| 字段名 | 固定 `reset_at`，ISO 8601 带时区偏移，**不得只给 epoch**（跨时区商户会算错） |
| 重置边界 | 日配额按 **UTC+8 自然日** 00:00 重置，与 `quota_usage.stat_date` 对齐；写死在契约里，不按租户时区变 |
| 必须同时给 | `limit` + `used` + `reset_at` 三件套；只给 `reset_at` 商户无法判断"是不是真用完了" |
| Header 与 body 双给 | Header 的 `X-RateLimit-Reset` 供通用客户端读；body 的 `reset_at` 供业务提示文案用 |

超限返回 `429` + `80500002`；**不得返回 200 + 业务失败码**。

**为什么日配额不能只靠 `Retry-After`**：`Retry-After` 是"建议几秒后重试"，适合 QPS 抖动；日配额用尽要等到次日，必须告诉商户确切时刻，否则它可能每秒重试一整晚。

---

## 10. OpenAPI 工程化

> **契约来源**：接口 schema 的唯一来源是**代码注解**（springdoc 直接扫描 Controller 生成），不维护独立的手写 yaml。本文 §11 登记族前缀与最小集 operation，§2–§9 定义信封、签名、幂等、错误、版本等跨接口公共规则；逐接口字段以代码注解与 DTO 为准，DTO 定义见各业务文档与本册 §11。
>
> 接口规模以代码生成结果为准；改接口时同步改 §11 索引。

| 项 | 要求 |
|---|---|
| 生成 | springdoc 注解生成；禁止手写 YAML 与实现并存 |
| 标注补齐 | 生成时通过注解补齐 `x-permission-code` / `x-idempotency` / `x-tenant-scope` / `x-audit-action`、4xx/5xx、成功/错误示例；禁止手改生成物 |
| 校验 | CI 比对“接口快照 vs 生成结果”，不一致即失败；比对范围限本文 §11 已登记的 operation |
| 示例 | 每个接口必须有请求/响应示例（含错误示例）；示例必须能通过对应 DTO 校验 |
| 错误码表 | 每个接口声明可能返回的码清单，与 13 对齐；错误信封固定 `code/message/trace_id/details`（可带 `request_id`） |
| 权限标注 | 每个接口标注 `x-permission-code`（与 06 注册表一致）；后台/管理接口标 `INTERNAL`（指非开放 API，**不含跨模块 HTTP**），公开接口标 `PUBLIC` |
| 租户标注 | 每个接口标注 `x-tenant-scope`，取值**必须是 06 §2 数据域四值之一**，或 `PUBLIC`（免签、不校验数据域）：`PLATFORM` / `SERVICE_PROVIDER` / `MERCHANT` / `DIRECT_MERCHANT` / `PUBLIC`。CI 按此白名单校验，出现其他值即失败 |
| 应用级标注 | 接口若限定到具体应用，另标 `x-app-scope: true`（布尔）。`APP` 不是数据域，不得写进 `x-tenant-scope` |
| 幂等标注 | 每个接口标注 `x-idempotency`：`NATURAL` / `REQUIRED` / `SESSION` / `NONE` |
| 审计标注 | 每个接口标注 `x-audit-action`：`READ` / `CREATE` / `UPDATE` / `DELETE` / `EXECUTE` / `APPROVE` / `CLOSE` |
| 响应签名 | 除 `GET /v1/helper/ping` 外，所有开放 API 响应必须带 `X-Response-Signature`；CI 用固定向量验签 |
| 探活示例 | `GET/POST /v1/helper/ping`、`sign/verify`、`callback/test` 必须有请求/响应示例与错误示例 |
| SDK 生成 | SDK 由生成的 OpenAPI 产出，不手写；语言与职责见 07-8 §9 |
| 发布 | 文档随版本发布；变更通知走公告（07-7） |

### 10.1 契约治理约定

| 约定 | 内容 |
|---|---|
| 单一来源 | 代码注解 → 生成 OpenAPI → 生成 SDK，三段单向，禁止反向手改 |
| 破坏性变更 | 路径加版本（`/v2/`）；旧版至少保留 6 个月并提前 90 天通知 |
| 字段变更 | 新增可选字段 = 兼容；删字段/改语义 = 不兼容，走新版本 |
| 未登记接口 | 不在本文 §11 登记的 operation 不得上线（§11 三条纪律） |
| 跨模块调用 | 不进 OpenAPI、不设内部 HTTP 族，走 `pay-contracts` 的 Java 接口（10 §5.3） |

### 10.2 逐接口字段的承载位置

逐接口字段不在本文重复罗列，按接口性质分别落在三处，三处合起来即完整契约：

| 接口性质 | 字段定义在哪 |
|---|---|
| 开放 API（`/v1/pay`、`/v1/refund`、`/v1/split`、`/v1/{域}/query` 等） | 本文 §11 登记 operation + 对应业务文档的字段表（如支付单字段见 26 T-38）+ 代码 DTO 注解 |
| 渠道适配接口 | `15` §2.1 的具名 DTO（`PayRequest`/`PayResponse`/`RefundRequest` 等，已到字段级） |
| 后台/管理接口（`/v1/admin`、`/v1/partner`、`/v1/mch`） | 各业务文档的页面与操作规格 + 代码 DTO 注解 |

**改契约的顺序固定为**：先改 DTO 注解 → 生成 OpenAPI → 跑比对校验 → 再改本文 §11 索引。**禁止先改文档后改代码**，否则索引会指向不存在的 operation。

---

## 11. 接口清单（按域，最小集）

接口先按**族**分，族决定鉴权方式、限流策略和是否对外可见；族内再按域细分。

| 族 | 路径前缀 | 鉴权 | 对外 | 用途 |
|---|---|---|---|---|
| 交易族 | `/v1/pay/*`、`/v1/refund/*`、`/v1/split/*` | 应用密钥签名 | 是 | 支付、查单、关单、撤销、退款、分账、预授权 |
| 查询族 | `/v1/{域}/query`、`/v1/{域}/list` | 应用密钥签名或后台令牌 | 是 | 订单、退款、结算、对账、分润、报表、工单的分页查询 |
| 扩展族 | `/v1/ext/*` | 应用密钥签名 | 是 | Webhook 订阅、文件、通知、AI、存储、自助进件 |
| 辅助族 | `/v1/helper/*` | 应用密钥签名 | 是 | 身份重定向、沙箱调试、签名自测、错误码查询、**金额试算**（`/v1/helper/fee/estimate`，无副作用，供商户下单前算手续费与分账） |
| 身份族 | `/v1/auth/*`、`/v1/account/*` | 分级：登录前匿名（仅 login/sms）；其余后台会话令牌 | 是（四端后台） | 登录、登出、刷新、短信登录、账号/角色/权限码；不并入 §11 开放 API 最小集 |
| 后台族 | `/v1/admin/*`、`/v1/partner/*`、`/v1/mch/*`、`/v1/dm/*` | 后台会话令牌 | 内部 | 四端后台管理；直连商户端保留 `/v1/dm/*` 独立族（ADR-0006），以 DIRECT_MERCHANT 数据域区分 |

**族的三条纪律**：族与限流档位绑定（交易族按应用维度限流，查询族按应用 + IP，辅助族更严）；同一能力不得同时出现在两个族；新增族等于新增一份对外契约，需要评审，不允许随手加前缀。模块间调用不进 OpenAPI，不设内部族，不走内部 HTTP。

**本节登记对外契约的最小集**（见下表，含 1 个平台内部对账接口）。这些是必须对外承诺的骨干接口；其余后台/自助 operation 由代码注解生成，不在本文重复罗列（见 §10.2 的三处承载位置）。

**模块间调用不走 HTTP**：下列三个能力由 `pay-contracts` 的 Java 接口提供，不进入 OpenAPI，不设 `/inner/*` 族：

| # | 能力 | 承载方式 |
|---:|---|---|
| 1 | 路由决策 | `RouteService.decide()`（`pay-contracts/pay-route-api`） |
| 2 | 渠道参数查询 | `ChannelQueryApi.getParams()`（`pay-contracts/pay-channel-api`） |
| 3 | 交易终态通知结算 | `SettleApi.onTradeFinal()`（`pay-contracts/pay-settle-api`） |

**接口总数以代码生成的 OpenAPI 为准**：新增或删除 operation 时，同步改 §11 最小集索引与代码。接口计数只有生成结果这一个来源。

| 域 | 接口 | 方法 | 幂等 | operationId |
|---|---|---|---|---|
| 支付 | `/v1/pay/unified` | POST | 是 | `unified` |
| 支付 | `/v1/pay/query` | GET | 天然 | `query` |
| 支付 | `/v1/pay/close` | POST | 是 | `close` |
| 支付 | `/v1/pay/reverse` | POST | 是 | `reverse` |
| 收款 | `/v1/helper/identity/authorize` | GET（302 跳转） | 否（一次性 code） | `authorize` |
| 收款 | `/v1/helper/identity/token` | POST | 否（code 单次） | `token` |
| 辅助 | `/v1/helper/ping` | GET | 否（免签探活） | `ping` |
| 辅助 | `/v1/helper/ping` | POST | 否（验签探活） | `postPing` |
| 辅助 | `/v1/helper/sign/verify` | POST | 否（沙箱自测） | `signVerify` |
| 辅助 | `/v1/helper/callback/test` | POST | 否（沙箱触发） | `callbackTest` |
| 辅助 | `/v1/helper/fee/estimate` | POST | 天然（无副作用） | `feeEstimate` |
| 退款 | `/v1/refund/apply` | POST | 是 | `refundApply` |
| 退款 | `/v1/refund/query` | GET | 天然 | `refundQuery` |
| 分账 | `/v1/split/apply` | POST | 是 | `splitApply` |
| 分账 | `/v1/split/reverse` | POST | 是 | `splitReverse` |
| 分账 | `/v1/split/receiver/register` | POST | 是 | `receiverRegister` |
| 商户 | `/v1/mch/apply`（进件） | POST | 是 | `apply_1` |
| 商户 | `/v1/mch/query` | GET | 天然 | `query_1` |
| 应用 | `/v1/mch/apps/{appId}/rotate` | POST | 是 | `rotate` |
| 账单 | `/v1/bill/download` | POST | 是（异步任务） | `billDownload` |
| 对账 | `/v1/recon/batch`（平台内部） | POST | 批次唯一 | `batch` |
| 查询 | `/v1/trade/list` | GET | 天然 | `list` |

**身份族最小接口（后台/内部契约，不计入 24 个开放 API 最小集，但必须进 OpenAPI 快照）**：

| 域 | 接口 | 方法 | 幂等 | 说明 |
|---|---|---|---|---|
| 认证 | `/v1/auth/login` | POST | 否（凭证单次） | 四类账号密码登录；`entry` 限定入口，`tenant_id` 只由服务端解析，不接受客户端指定 |
| 认证 | `/v1/auth/logout` | POST | 是（重复登出返回成功） | 服务端令牌立即失效，不依赖前端丢弃 |
| 认证 | `/v1/auth/refresh` | POST | 否（刷新令牌单次） | 只续期；不得扩大租户、角色、数据域 |
| 认证 | `/v1/auth/sms/send` | POST | 否（60 秒频控） | 仅服务商端/商户端；先过人机校验；明文验证码不入日志 |
| 认证 | `/v1/auth/sms/login` | POST | 否（验证码单次） | 6 位、5 分钟、错 5 次作废；平台运营端不开放 |
| 账号 | `/v1/account/user` | GET/POST | GET 天然；POST 否 | 账号查询/创建/停用；不可删除 |
| 账号 | `/v1/account/role` | GET/POST | GET 天然；POST 否 | 角色模板与授权；内置角色不可改语义 |
| 账号 | `/v1/account/permission` | GET/POST | GET 天然；POST 否 | 权限码注册与查询；发布后不可改语义 |
| 治理 | `/v1/admin/view-as` | POST | 是（进入/退出按会话） | 只看模式；写操作一律拒绝，进入/退出各留审计 |

**身份族字段最小集**：登录请求 `entry/login_name/password/sms_code`；登出/刷新 `refresh_token`；短信 `mobile/scene`；账号 `login_name/owner_type/status`；角色 `role_code/role_name`；权限 `perm_code/domain/object/action`；只看模式 `target_tenant_id/reason/approval_no`。登录响应返回 `token/expires_at/token_version`，其余响应走 12 §2.3 统一信封；`tenant_id` 不接受客户端传入，只由令牌/服务端解析。错误码按 13 对应 401/403/429。

**身份族三条纪律**：`/v1/auth/*` 的登录前接口不得要求会话令牌，登录后接口必须校验令牌；`/v1/account/*` 只走后台会话，不走应用签名；`/v1/admin/view-as` 必须带平台运营令牌 + 二次验证。错误码统一按 13；登录日志、会话、代操作按 06/07-7。

**helper 环境限制**：`GET /v1/helper/ping` 免签，只测网络可达，不受 IP 白名单限制；`POST /v1/helper/ping` 需签，校验 `app_id`、IP、应用状态与签名；`/v1/helper/sign/verify`、`/v1/helper/callback/test` 仅沙箱开放，生产环境返回明确“不支持”错误。`sign/verify` 只返回规范化待签串与布尔结果，不得回显 `app_secret`。

**金额试算 `POST /v1/helper/fee/estimate`**（无副作用，商户下单前可先算清）：

| 项 | 规则 |
|---|---|
| 请求字段 | `appId`（必填）、`amount`（必填，分）、`sourceId`（选填，指定号源）、`scene`（必填）、`receivers`（选填，分账接收方清单） |
| 响应字段 | `feeAmount`（手续费，分）、`settleAmount`（应结算，分）、`rateVersion`（命中的费率版本）、`channelCode`、`splitDetail`（分账明细，有 `receivers` 时返回） |
| 算法 | 与正式下单**同一套** `pay-kernel` `FeeCalculator` / `SplitAllocator`，不得另写一份 |
| 一致性 | 若请求带 `sourceId` 且该号源费率在试算后被改版，**试算结果不代表最终扣费**，响应须带 `rateVersion` 供商户比对 |
| 限流 | 按应用维度限流，比下单更严（试算不应成为压测入口） |
| 审计 | 只记调用次数与耗时，不落业务单据；不产生 `pay_no` |

**为什么试算必须复用 kernel**：试算与正式扣费若用两套算法，商户会发现"算出来 3 元、实际扣 3.05 元"，这是费率纠纷的常见来源。同算法、同费率快照，只差是否落单。

**身份重定向两接口的调用链**（用户标识不在我方系统落地，只做一次性中转）：

```text
GET /v1/helper/identity/authorize
  → 校验 appId / 租户绑定 / redirect_uri 白名单 / scope / state
  → 302 到微信或支付宝授权页
  → 渠道回调我方 /v1/helper/identity/callback
  → 生成一次性 code，302 回 redirect_uri?code=xxx&state=原值
POST /v1/helper/identity/token
  → 校验 code（60 秒内、单次）+ 应用签名
  → 返回 openId 或 userId（按渠道与 AppID 隔离）
```

六条规则：`redirect_uri` 必须白名单精确匹配（不做前缀匹配，防开放重定向）；`state` 原样回传且绑定会话，防 CSRF；code 60 秒有效、用后即废、重放返回"code 已使用"；同一自然人跨渠道、跨 AppID 的标识**不合并**；完整标识不得出现在 URL、日志与前端存储；签名、租户绑定、scope 三项必须同时校验，缺一即拒。

**模块契约**（不进 OpenAPI、不经接入层）：`RouteService.decide()`、`ChannelQueryApi.getParams()`、`SettleApi.onTradeFinal()`，由 `pay-contracts` 提供接口、对应模块提供实现，调用方注入接口直接调用。

---

## 12. 验收要点

1. CI 校验：实现与 OpenAPI 快照不一致即构建失败。
2. 签名：篡改 body、时间偏移 6 分钟、nonce 重放，三种均被拒。
3. IP 白名单为空 → 拒绝（不是放行）；`GET /v1/helper/ping` 免签探活除外。
4. 幂等：同键同参返回首次快照（状态变了也不变）；同键异参冲突。
5. 错误码：任一码能查到 `retryable` 与 `action`；未知码按 `retryable` 兜底不崩。
6. 回调：非 200 触发退避；`event_id` 重发不变；死信可重发且留操作人。
7. 限流：429 + `Retry-After`，不是 200 + 业务失败。
8. 版本：不兼容变更必须新路径，旧版保留期可验证。
9. 金额：全链路整数分；构造小数请求被拒。
10. 字段裁剪：同一接口在不同角色下响应字段不同（服务端裁剪，非前端隐藏）。
11. 响应签名：篡改响应 body、HTTP status、请求 nonce 任一，商户验签失败；4xx/5xx/429 响应同样带 `X-Response-Signature`。
12. 签名方式：`HMAC_SHA256` 本期唯一开放且可用；RSA2 扩展位本期不启用，传 RSA2 返回 `10300003`。
13. 密钥轮换：7 天内新旧 `X-Key-Id` 均可验；第 8 天旧密钥失败并给明确错误，不是静默放行。
14. 探活：`GET /v1/helper/ping` 免签可达；`POST /v1/helper/ping` 缺签名/IP 被拒；`sign/verify`、`callback/test` 生产环境返回“不支持”。
15. SDK/OpenAPI：SDK 由 OpenAPI 生成；下单、查单、回调验签示例可在沙箱跑通。
16. 文档一致：`07-8` §5/§7、`07-3` §5.3、`08` §4.1、`20` §4.4 的凭证字段与本节一致，无第二套叫法。
17. 字段级门禁：生成的 OpenAPI 中，本文 §11 已登记的 operation 全部具备 4xx/5xx、请求 schema、响应 schema、成功示例、错误示例、权限码，缺一即 CI 失败。
18. 错误码闭合：所有错误示例的 `code` 都能在 13 中查到；所有 `x-permission-code` 都在 06 注册表（`PermissionRegistry.java`）中，`INTERNAL` / `PUBLIC` 除外。
19. 索引一致：本文 §11 登记的最小集 operation 与生成结果逐条对应，无「文档有、代码无」或「代码有、文档未登记」的孤儿接口。
20. 破坏性变更：契约比对必须报「无破坏性变更」；新增必填参数、删除 path/operation/响应码均须拦截。

---

## 13. SDK 交付规范

| 项 | 规则 |
|---|---|
| 生成方式 | SDK 由 OpenAPI 生成，不手写；禁止 SDK 与契约两套字段 |
| 语言范围 | Java / Go / PHP / Node；其他语言按 OpenAPI 自行生成 |
| SDK 职责 | 组装 Header、签名、验响应签名、解析错误、按 `retryable` 重试 |
| 不做什么 | 不封装业务判断、不自动换单号、不保存密钥明文 |
| 示例 | 每个语言至少一个“下单 + 查单 + 回调验签”可跑示例 |
| 版本 | SDK 版本与 API 版本绑定；弃用提前 90 天通知，旧版至少保留 6 个月 |

`07-8` §9 只保留商户可见的产品要求（语言覆盖、示例、版本与下载入口），上述实现口径在本节维护。

