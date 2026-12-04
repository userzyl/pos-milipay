# P2-09 pay-notify 通知投递 证据（核心切片）

> 日期：2026-12-04
> 结论：**Webhook Outbox、9 阶退避、死信/重投、端点契约完成**；站内信/邮件/短信、频控/退订、交易/退款事件生产者接线未完成。真实商户回调未联调（隧道映射错误，见 P2-07 证据）。

## 1. 交付

| 项 | 内容 |
|---|---|
| 契约 | `WebhookEndpointApi`：端点查询（按应用/按租户）、投递记录；merchant 实现，notify 不直连商户表 |
| Outbox | `outbox_message` PO/Mapper；`(aggregate_type, aggregate_id, event_type)` 唯一去重 |
| `NotifyService` | 事件落 Outbox → 到期扫描 → 端点签名/HTTP 投递 → 每次尝试写 `webhook_delivery` → 9 阶退避（15s/30s/3m/10m/30m/1h/2h/6h）→ 9 次后 DEAD → 可重投 |
| 安全 | 默认拒绝 `http://` 端点；仅 `pay.notify.allow-http=true` 的本地测试允许 |
| 调度 | `@Scheduled` 轮询（可切 XXL-JOB）；通知失败只记日志，不影响交易 |
| 管理 | `/v1/admin/notify/messages`、`/v1/admin/notify/resend`（平台域） |

## 2. 测试

```text
NotifyServiceTest 6 个全绿：重复事件去重、成功投递、失败退避、第 9 次死信、
默认拒绝 http、死信重投
```

使用本机 HttpServer 验证真实 HTTP 投递；未向外部地址发送任何请求。

## 3. 未完成/缺口

| 项 | 状态 |
|---|---|
| 站内信/邮件/短信渠道 | 未实现（仅 Webhook） |
| 频控/退订 | 未实现 |
| 交易/退款事件生产者接线 | 未接线：trade/reverse 未调用 `NotifyApi`；Outbox 可发布但尚无业务调用方 |
| 真实商户端点 | 未联调：隧道 `3a959b2978.xicp.fun:443` 当前映射到 `192.168.0.135:3389`（RDP），不是本地 8080 |
| 回调收敛/异常池/24h | P2-07 剩余，未完成 |

## 4. 事件生产者接线（2026-12-04 补充）

- `NotifyApi` 扩展 `NotifyEvent` + `publish`；`NotifyService` 实现。
- trade 下单后发布 `payment.processing/success/failed`；reverse 退款后发布 `refund.processing/success/failed`。
- 发布为 best-effort：通知模块缺失或发布异常只记日志，不影响交易/退款响应；Outbox 幂等去重。
- 单测覆盖构造函数接线；通知失败不影响主链的语义由 try/catch 与 Outbox 异步投递保证。

## 5. 仍未实现

- 站内信/邮件/短信渠道、频控/退订（当前仅 Webhook）。
- 真实商户端点投递（隧道映射仍指向 3389）。
- 回调收敛/异常池/24h 终态（P2-07 剩余，隧道未通）。

## 6. 频控/退订/站内信（2026-12-04 补充）

- 频控：租户+事件类型分钟级 Redis 计数，默认 600/分钟，超限消息置 FAILED 并 60s 后重试（`RATE_LIMITED`）；Redis 不可用时不阻断投递。
- 退订/恢复：`WebhookEndpointApi.setStatus` + `/v1/admin/notify/endpoint/status`，停用端点后后续事件不再匹配。
- 站内信：Outbox 作为消息记录（`aggregate_type=INBOX`），`GET /v1/account/notifications` 按会话租户查询；发布即完成，不走 HTTP。
- 邮件/短信：无 SMTP/短信服务商凭据，未实现真实发送，显式标记缺口。

## 7. 邮件/短信通道接口与模板（补充）

- `TemplateRenderer`：`${key}` 渲染，缺参拒绝。
- `MessageChannel` SPI + `SmtpEmailChannel`/`SmsMessageChannel`：无 SMTP/服务商凭据时 `configured=false`。
- `sendEmail/sendSms`：模板渲染后写 Outbox；未配置通道落 `DEAD / CHANNEL_NOT_CONFIGURED`，不伪造发送成功。
- 3 个单测；真实发送待凭据。
