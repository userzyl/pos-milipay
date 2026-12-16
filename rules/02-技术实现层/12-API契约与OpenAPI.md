---
name: pos-milipay-rule-02-12
description: POS-MiliPay 02/12 API 契约：信封、签名、幂等、Webhook、版本、分页与 OpenAPI 门禁。
scope: 单个项目生效；总索引见 AI-项目规则.md
来源文档: 开发文档-分层版/02-技术实现层/12-API契约与OpenAPI.md
---

## §12 API 契约与 OpenAPI

## 硬性要求

- 金额一律整数分 `long`；时间用 ISO-8601 带时区；枚举用短字符串；字段白名单在服务端执行（§1）。
- 成功信封 `code/message/request_id/data/trace_id`；失败信封 `code/message/request_id/retryable/action/doc_url`；`message` 不得含渠道原文与内部细节（进件驳回原因放 `data` 例外）（§2.3、§5）。
- 待签串 `app_id + timestamp + nonce + method + path + sha256(body)`，顺序不得重排；时间窗 ≤5 分钟；nonce 不可重复；IP 白名单为空即拒绝；验签失败 `10300001`（§3.1）。
- 响应签名覆盖 4xx/5xx、限流与错误信封；唯一例外 `GET /v1/helper/ping`；密钥轮换 7 天（§2.1、§3.4）。
- 幂等必须返回首次结果快照，不是当前最新状态；键=单号+商户；保留 ≥24 小时；同键异参 `10200008`/`20200001`（§4）。
- Webhook 仅“HTTP 200 且 body 含 `code:"0"`”为成功；9 阶退避总窗口约 9 小时 44 分；按 `event_id` 去重；重发是同一条通知重发；死信可重发并记录操作人（§6）。
- 字段语义变更、删字段、改必填均为不兼容，必须走新版本；旧版至少保留 6 个月并提前 90 天通知（§7）。
- 分页 `page/page_size` 默认 20、上限 100；批量 ≤100 且逐条返回；`offset > 1000` 改游标；导出异步 + 短签名 URL + 水印（§8）。
- 超限返回 429 + `80500002`，不得返回 200；日配额按 UTC+8 自然日 00:00 重置；必须返回 `limit/used/reset_at`（§9）。
- OpenAPI 注解是唯一来源，禁止手写 YAML；CI 快照不一致即失败；未登记 operation 不得上线（§10）。
- 每个 operation 必须标注 `x-permission-code`、`x-tenant-scope`、`x-idempotency`、`x-audit-action`、`x-app-scope`；`x-tenant-scope` 只允许 `PLATFORM/SERVICE_PROVIDER/MERCHANT/DIRECT_MERCHANT/PUBLIC`，出现其他值即失败（§10）。
- 对外最小集 24 个开放 API（§11）。

## 禁止项

- 禁止用 200 + 业务失败码（§2.1）。
- `X-Tenant-Id` 服务端必须忽略，不得据此定归属（§2.1）。
- 响应体不得新增签名字段（§2.3）。
- 禁止同一错误码在不同接口含义不同、废弃码复用、只给文案不给码（§5）。
- 禁止未登记 operation 上线（§10）。
- 禁止把渠道原文透给商户（§2.3、§15）。

## 阈值/枚举/分级

- `action` 枚举：`RETRY / SWITCH_PAYMENT_METHOD / CONTACT_SUPPORT / NONE`（§5）。
- 幂等键长度 ≤64，字符集 `[A-Za-z0-9_-]`；指纹 SHA-256（§4、27 DS-52）。
- 签名时间窗 5 分钟；Webhook 9 阶；旧版本保留 6 个月；配额三件套 `limit/used/reset_at`（§3.1、§6、§7、§9）。
- 契约规模目标：345 paths / 388 operations / 428 schemas（清单口径，以 OpenAPI 快照为准）。

## 检查/门禁

- CI 快照比对不一致即失败；字段门禁缺一即失败（§10）。
- `AC-API-001～009` 全绿；沙箱首笔五项全通（§11、21 §3.1）。
- 响应签名覆盖所有响应（ping 例外）；验签失败不得降级（§3.4）。

## 例外

- `GET /v1/helper/ping` 不要求响应签名（§2.1）。
- 进件驳回原因允许在 `data` 中出现渠道原因，但不得含渠道密钥/内部堆栈（§2.3）。

## 覆盖补充

- 身份重定向六条：`redirect_uri` 白名单精确匹配（防开放重定向）；`state` 绑定防 CSRF；code 60 秒单次；跨渠道/跨 AppID 标识不合并；完整标识不得出现在 URL/日志/前端（§11）。
- helper 环境限制：`sign/verify`、`callback/test` 仅沙箱，生产返回“不支持”；`sign/verify` 不得回显 `app_secret`；`GET /helper/ping` 免签且不受 IP 白名单；金额试算必须复用 `pay-kernel` 同一算法（§11）。
