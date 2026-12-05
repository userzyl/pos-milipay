# P2-10 pay-settle 结算 证据（核心切片）

> 日期：2026-12-04
> 结论：**记账引擎、结算六项公式、划付双人复核核心完成**；结算生成前对账/差异校验、分账/分润/保证金/发票、管理接口未完成。

## 1. 交付

| 项 | 内容 |
|---|---|
| 数据层 | `account`、`account_balance`、`account_flow`、`voucher`、`entry`、`settle_order`、`payout_order` 7 表 PO/Mapper |
| `LedgerService` | 过账同一事务写余额/流水/凭证/分录；流入=流出否则拒绝；余额不足拒绝；`ref+biz` 幂等；余额恒等式校验 |
| `SettleService` | 应结 = 交易总额 − 手续费 − 退款 − 调账 − 争议冻结 − 欠款抵扣；负数拒绝；同租户/账期/周期唯一；确认 |
| `PayoutService` | 草稿→双人复核→提交→回执；复核人不得相同且不得为创建人；未知不自动重试 |
| 配置 | `pay.settle.enabled` + 平台库 Mapper 扫描 |

## 2. 测试

```text
SettleCoreTest 7 个全绿：借贷不平、余额不足回滚、平衡过账写流水/分录、
六项公式、负结算拒绝、双人复核同人拒绝、双人复核通过
全仓 226 个执行用例 0 失败
```

## 3. 未完成

- 结算生成前“对账完成/差异处置/恒等式”三校验未接（依赖 P2-11）。
- 分账/分润/保证金/发票/管理接口未实现。
- 真实 DB 模拟过账冒烟未执行（本轮仅单测）；下一增量补。
- 划付只做到状态机，无真实银行/渠道回执（安全边界：不自动划付）。

## 4. 管理查询接口（补充）

- `/v1/admin/settle/balances|flows|vouchers|orders|payouts` 平台域只读查询。
- 与 recon/govern 的查询接口一起，OpenAPI 快照更新为 **99 paths / 107 operations**。

## 5. 发票与红冲（补充）

- `InvoiceService`：蓝票价税合计含税口径、红票必须引用原票且金额一致、红冲后原票不可交付；发票只追加。
- `/v1/admin/settle/invoices`（GET）、`/invoice`（POST，type=BLUE/RED）。
- 3 个单测；OpenAPI 更新为 **106 paths / 115 operations**。
- 本地全模块启动配置已固定到 git 忽略的 `config/local/application-local.yml`，后续快照重生成无需再拼配置。

## 6. 分账（补充）

- `SplitService`：合计不超过支付金额、接收方必须 AUTHORIZED/ACTIVE、单接收方不超过 effective_cap_bp 上限；每接收方一条 split_order。
- 3 个单测；渠道分账与回退、分润账单/发放未做。
- CI 增加快照字段门禁步骤 `node scripts/check-openapi-fields.mjs`。

## 7. 分润与发放（补充）

- `ProfitService`：金额=基数×比例四舍五入；未确认不可发放；发放单一次一行、PENDING→PAID 人工回填凭证。
- 3 个单测；分润链多级求和校验/自动打款（永不允许）未做。

## 8. 分账/分润管理接口（补充）

- `/v1/admin/settle/profits`、`/split`、`/profit/confirm`、`/profit/bill`。
- OpenAPI 更新为 **110 paths / 119 operations**；字段门禁 119/119。

## 9. 渠道分账调用（补充）

- `ChannelAdapter.split` SPI；微信/支付宝 simulation 返回 PROCESSING，真实缺凭据明确未就绪。
- `SplitService` 先校验适配器 ready，再落 split_order 并调用渠道；渠道 FAILED 时订单置 FAILED。
- 渠道回退（split reverse）仍未实现。

## 10. 分账回退（补充）

- `SplitService.reverse`：仅 PROCESSING/SUCCESS 可回退，原因必填，置 REVERSED 并留原因；渠道回退调用未实现。

## 11. 渠道分账回退调用（补充）

- `ChannelAdapter.splitReverse` SPI；微信/支付宝 simulation 返回 PROCESSING，真实缺凭据未就绪。
- `SplitService.reverse` 查找原单渠道适配器，未配置拒绝；渠道 FAILED 时不置 REVERSED。

## 12. 真实过账冒烟（2026-12-05）

- 新增 `/v1/admin/settle/ledger/post`（平台域，真实调用 LedgerService）。
- 3306 冒烟：A_SMOKE1 1000 → 900，A_SMOKE2 0 → 100；account_flow 2、voucher 1、entry 2；凭证号返回。数据已清理。
- 修复 `TradeConfig.readPem`：内联 APIv3 key 被误当文件路径导致 CI 启动失败；现内联值原样返回、file: 才读文件。
