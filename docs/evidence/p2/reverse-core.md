# P2-08 pay-reverse 退款逆向 证据（核心切片）

> 日期：2026-12-04
> 结论：**退款申请/可退基数/幂等/冻结占用/状态轨迹/查询完成**；争议与拒付仅落数据层，处置流程未实现。真实渠道退款未联调，simulation 只返回 PROCESSING。

## 1. 交付

| 项 | 内容 |
|---|---|
| 数据层 | `refund_order`、`refund_order_trace`、`dispute_case`、`chargeback_case`、退款幂等记录 PO/Mapper |
| 契约 | `TradeQueryApi` 增加支付单快照与 `markRefunded`；trade 实现，reverse 只经契约读交易、回写退款结果 |
| `RefundService` | 可退基数 = 支付金额 − 已成功/处理中/冻结退款；申请即占用；`out_refund_no` 幂等（同参返回首次、异参 `10200008`）；超额 `20100002`；未知保持 PROCESSING；成功写轨迹并通知 trade 改支付状态 |
| 接口 | `POST /v1/refund/apply`、`GET /v1/refund/query`；租户来自已验签应用 |
| 适配器 | 微信/支付宝 simulation 退款返回 PROCESSING；真实退款仍明确 `AdapterNotReady` |

## 2. 测试与运行冒烟

```text
全仓 clean package → BUILD SUCCESS
新增 RefundServiceTest 5 个：成功、超额、未支付、同键异参、仿真处理中
```

真实 3306 + Redis 冒烟（退款 simulation，未触达真实渠道）：

| 场景 | 结果 |
|---|---|
| 申请退 300（原单 1000） | 200；`status=PROCESSING`、`refundable_before=1000`、`after=700` |
| 同 out_refund_no 重放 | 200，同一 `refund_no`，幂等 hit_count=1 |
| 再申请 800 | 400 `20100002`，提示可退 700 |
| 签名查询退款 | 200，返回同一退款单 |
| 数据库 | refund_order 1、refund_order_trace 2、idempotency 1 |

冒烟数据已清理；未执行任何真实支付/退款/关单。

## 3. 未完成

| 项 | 状态 | 说明 |
|---|---|---|
| 争议 `dispute_case` | 仅数据层 | 冻结/释放/首响时限流程未实现 |
| 拒付 `chargeback_case` | 仅数据层 | 举证/责任/扣划流程未实现 |
| 渠道退款真实联调 | 未完成 | 支付宝沙箱 AppID 缺失、出口 IP 未加白；微信无真实退款调用（安全边界禁止生产资金操作） |
| 退款成功真实收敛 | 未完成 | 需渠道回调/查单，当前 simulation 保持 PROCESSING |
