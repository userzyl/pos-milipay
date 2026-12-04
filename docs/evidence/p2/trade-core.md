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

## 5. 渠道材料盘点与真实联调（2026-12-04）

材料已从 `开发文档-分层版` 移到仓库内 **git 忽略**目录 `config/local/channel/`，并在 `.gitignore` 增加 `config/local/`；未读取/输出任何密钥明文。

| 渠道 | 有 | 缺 |
|---|---|---|
| 微信 | APIv3 商户私钥 PEM、商户公钥证书 PEM、证书 p12、APIv3 密钥、v2 密钥、AppID、商户号（尾号 9860）、微信支付公钥 | 公网 HTTPS 回调域名（本地联调无法收回调） |
| 支付宝 | 应用私钥（RSA2048）、应用公钥、支付宝公钥、AppID（尾号 8385） | **沙箱 AppID/沙箱密钥**（现有 AppID 在沙箱网关返回 `isv.invalid-app-id`）；生产网关返回 `isv.illegal-client-ip`，需把出口 IP 加入应用白名单 |

真实只读探测（不产生支付，仅查不存在的单）：

| 渠道 | 结果 | 判定 |
|---|---|---|
| 微信 APIv3 | `HTTP 404 ORDER_NOT_EXIST` | 签名、商户号、序列号、私钥均被接受，**真实鉴权打通** |
| 支付宝沙箱网关 | `HTTP 200 40002 isv.invalid-app-id` | 当前 AppID 不是沙箱应用 |
| 支付宝生产网关 | `HTTP 200 40006 isv.illegal-client-ip` | 应用与签名被识别，出口 IP 未在白名单，**需用户加白** |

复现命令（凭据只经环境变量传入，不落日志）：`PAY_CHANNEL_PROBE=1 ... mvn -pl pay-shared/pay-adapters test -Dtest=ChannelLiveProbeTest`。

本地配置 `application-local.yml` 已引用上述文件路径（ignored），适配器 `mode=prod`；未执行任何真实支付。

## 6. 支付宝沙箱与回调隧道（2026-12-04 补充）

- 沙箱材料：`APPID.txt`、应用私钥、应用公钥、支付宝公钥；已移到 `config/local/channel/支付宝沙箱环境/`（git 忽略），AppID 尾号 4447，与生产凭据分开。
- 适配器真实沙箱探测：`HTTP 200 40004 ACQ.TRADE_NOT_EXIST`，说明沙箱 AppID/私钥/RSA2 签名被接受；未创建任何交易。
- 生产微信探测仍为 `HTTP 404 ORDER_NOT_EXIST`（只读查单）。
- 回调隧道 `https://3a959b2978.xicp.fun`：DNS 解析 115.236.153.174，TLS 可建连，但花生壳映射当前指向 `192.168.0.135:3389`（RDP），不是本机 8080；外部请求空响应。**回调端到端未联调**，需把映射改为 8080。
- 本地 8080/18080 均 `GET /v1/helper/ping` 200；隧道问题在映射配置，不在应用。

## 7. 隧道复测（2026-12-04 23:07）

用户称映射已改 127.0.0.1:8080，但花生壳日志仍显示 `3a959b2978.xicp.fun:443 connecting 127.0.0.1:3389`；外部 `GET /v1/helper/ping` 仍 `000`，本地 8080 为 200。**映射修改未生效**，需重载/重启花生壳客户端后复测；回调链路仍未联调。

## 8. 回调收敛/异常池/24h（补充）

- 支付宝回调 `/v1/callback/alipay`：RSA2 验签、金额校验、`callback_record` 幂等、订单状态与轨迹收敛。
- 微信回调 `/v1/callback/wxpay`：路径已登记，APIv3 验签/解密未接入，显式返回 `10200013`，不伪造成功。
- 异常单三池 + `autoCloseExpired`：24h 只关闭为 IGNORED/REGISTERED，不改交易状态。
- 5 个单测覆盖成功收敛、金额不符、重复回调、未知进池、24h 关闭。
- 新增 2 个回调路径，OpenAPI 快照待下次全模块启动时重生成（预计 101 paths/109 ops）。
