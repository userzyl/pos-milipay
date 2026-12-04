# P2-11 pay-recon 对账 证据（核心切片）

> 日期：2026-12-04
> 结论：**批次/明细/汇总/差异数据层与对账匹配、三轮新增、24h 自动终态完成**；文件拉取解析、价税巡检、调账执行、管理接口未完成。

## 1. 交付

| 项 | 内容 |
|---|---|
| 数据层 | `recon_batch`、`recon_detail`、`recon_summary`、`recon_diff`、`recon_file`、`price_tax_check`、`adjust_order` PO/Mapper |
| `ReconService` | 按支付单/渠道流水匹配；识别 MATCHED / AMOUNT_DIFF / FEE_DIFF / STATUS_DIFF / PLATFORM_ONLY / CHANNEL_ONLY；批次计数与状态；差异 `owner` 可空、24h deadline |
| 三轮 | 重复批次不原地重跑，`nextRound` 新建下一轮；第三轮后拒绝 |
| 24h 终态 | 超期 OPEN 差异 → CLOSED/IGNORED，不修改交易/结算 |
| 汇总 | 按商户聚合平台/渠道笔数与金额、差额、是否平 |

## 2. 测试

```text
ReconServiceTest 4 个全绿：匹配/金额差/平台单边/渠道单边、下一轮、第三轮拒绝、24h 自动关闭
全仓 230 个执行用例 0 失败
```

## 3. 缺口与注意事项

- 账单文件拉取/解析（`recon_file` 仅数据层）、价税巡检、调账单执行/双人复核未实现。
- `recon_summary` 的 DDL 唯一键 `uk_2(tenant_id)`、`uk_3(mch_no)` 会限制多商户汇总，需在 DDL 评审中确认/修正；当前实现未做真实库汇总冒烟。
- 结算前“对账完成/差异处置/恒等式”三校验尚未接入 settle。

## 4. 价税/调账（补充）

- `PriceTaxService`：应计≠实计即 FAIL；`assertNoOpenFailure` 供结算前阻断。
- `AdjustService`：挂原单、原因码必填、双人复核（不得同人/操作人）、未复核不可执行；执行回填凭证号。
- 新增 4 单测；调账实际记账仍由结算域执行，文件解析未做。

## 5. 账单文件解析（补充）

- `ReconFileService`：CSV（pay_no,amount,fee,status）解析、金额合计、文件 SHA-256 摘要去重、坏行记 FAILED。
- 重复文件不重复解析；解析失败保留记录，区分“没对账/没收到文件”。
- 3 个单测；对象存储下载/拉取任务仍未做。

## 6. 账单文件拉取（补充）

- `ReconFileService.pullAndParse`：从短时签名 URL HTTP GET 后解析；非 200 不落 PARSED；不持有对象存储密钥。
- 新增 1 个回环 HttpServer 单测。
