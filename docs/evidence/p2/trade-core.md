# P2-07 pay-trade 交易主链 证据（核心切片）

> 日期：2026-12-04
> 结论：**下单/幂等/风控/路由/归属快照/渠道调用/查询/关单核心完成**；微信、支付宝适配器已按官方签名规范实现，simulation 模式联调通过。真实沙箱未完成（无商户号/证书/私钥），回调、退款、异常池、24h 终态未完成。

## 1. 决策落地

| 决策 | 实现 |
|---|---|
| D4 归属快照 | 新增 `AttributionSnapshotApi` 契约；`AttributionSnapshotService` 聚合商户商务归属 + 渠道成本版本 + 商户费率版本；`ChannelQueryApi.currentCost()` 提供成本版本，缺失即返回 empty，不用占位值 |
| D5 两家渠道 | `WxPayAdapter`（APIv3：RSA-SHA256 Authorization、AES-GCM 回调待接）、`AlipayAdapter`（OpenAPI：RSA2 公共参数签名）；`mode=simulation|sandbox|prod`，simulation 只返回 PROCESSING |

## 2. 交付

| 项 | 内容 |
|---|---|
| 数据层 | `pay_order`/`pay_order_trace`/`order_attribution_snapshot`/`route_decision_log`/`callback_record`/`abnormal_order`/`idempotency_record` PO+Mapper |
| `TradeOrderService` | 校验应用/商户 → 幂等（同键同参返回首次快照、异参 `10200008`）→ 风控（REJECT/REVIEW 均拒绝）→ 路由 → 归属快照 → 适配器 ready 检查 → 同事务写快照/订单/轨迹/决策日志/幂等 → 渠道调用 → 状态与轨迹回写 |
| 接口 | `POST /v1/pay/unified`、`GET /v1/pay/query`、`POST /v1/pay/close`；tenant/mch 取自已验签应用，不信任请求体 |
| 关单 | 先查单；渠道 SUCCESS 拒绝关单；simulation 下 close 返回 PROCESSING，订单不变 |
| 适配器 | 微信：`method\nurl\ntimestamp\nnonce\nbody\n` RSA-SHA256；支付宝：除 sign 外字典序 `k=v&` RSA2；缺凭据 `ready=false`，落单前拒绝 |

## 3. 测试与运行冒烟

```text
./mvnw -B -T 1C clean package → BUILD SUCCESS（全仓 208 测试）
新增：pay-adapters 5、AttributionSnapshot 3、pay-trade 6
```

真实 3306 + Redis 冒烟（临时配置已删除，数据已清理）：

| 场景 | 结果 |
|---|---|
| 签名下单 1000 分 NATIVE | 200；`status=PAYING`、`channel_status=PROCESSING`、`fee=3`、`source_no=S_SMOKE` |
| 数据库落点 | pay_order 1、attribution_snapshot 1、trace 2（INIT/PAYING）、route_decision_log 1、idempotency 1 |
| 同 nonce 重放同请求 | 200，同一 `pay_no`，`hit_count=1` |
| 同单号改金额 | 400 `10200008` |
| 签名查单 | 200，返回同一订单 |
| 适配器签名单测 | 微信 Authorization、支付宝 sign 均用公钥验签通过 |
| simulation 语义 | pay/query/close 均 PROCESSING，未伪造 SUCCESS |

## 4. 未完成（显式）

| 项 | 原因 | 解除条件 |
|---|---|---|
| 微信/支付宝真实沙箱 | 无商户号、证书、私钥、APIv3 密钥 | 用户提供凭据并配置 `mode=sandbox` |
| 渠道回调 | 依赖回调路径登记与 P2-09 通知 | 契约确认后实现 `callback_record` 验签/收敛 |
| 退款/争议 | 属 P2-08 | 下一任务 |
| 异常池/24h 终态 | 需定时任务与查单收敛 | P2-07 后续增量/P2-11 |
| 微信回调解密 | 需 APIv3 密钥 | 回调实现时接入 |
