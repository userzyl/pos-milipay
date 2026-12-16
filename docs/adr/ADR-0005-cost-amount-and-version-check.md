# ADR-0005 成本校验以“版本存在且生效”为准，金额取 items_json.costFen（缺省显式豁免）

- 状态：**已批准**（用户确认日期：2026-12-05）
- 关联：审计 P2-5 / D-03 / CH-05；05 §8.5 D-1
- 影响范围：`ChannelQueryService.availableSources/currentCost`、`RouteSelector` 成本步

## 背景

审计要求：路由成本步必须校验成本版本存在且生效、金额非负；`costFen` 不能恒为 0 假装通过。
但 26 号文档的 `cost_version.items_json` 没有约定统一字段名，历史数据也没有成本金额列；
直接猜测字段名会引入静默错误。

## 决策（用户已批准）

1. 路由候选阶段**硬校验成本版本**：无 `status=EFFECTIVE` 且 `effective_from <= now` 的版本，
   该号源不进入候选（等价于 `COST_VERSION_MISSING`）。
2. **渠道级回退**：`cost_version.source_no IS NULL` 视为渠道级版本。号源查询先找号源级版本，
   不存在时回退渠道级；不得因号源无独立版本而误淘汰（`ChannelQueryService.currentCostVersion`）。
3. 成本金额从 `items_json.costFen`（兼容 `cost_fen`）读取；字段不存在时按 0 处理，
   但版本存在性/生效性/JSON 可解析性已校验。JSON 不可解析按不可路由处理。
4. 该“金额缺省为 0”属于技术豁免，到期条件见下；不改变“成本版本校验失败即淘汰”的硬约束。

## 豁免范围与到期条件

| 项 | 内容 |
|---|---|
| 豁免对象 | `items_json` 未配置 `costFen` 时成本金额按 0 计 |
| 不豁免 | 成本版本缺失/未生效/JSON 不可解析仍淘汰；成本金额为负仍拒绝 |
| 到期条件 | `cost_version.items_json` 成本项字段在 26 号文档定稿并在 24 号配置键表登记后，移除本豁免并强制金额非负 |
| 复核责任人 | 平台商务 + 财务（配置治理评审） |
| 登记位置 | 本文、24 §5 ADR 索引、`docs/开发进度核对.md`、`docs/registry/documents.json` |

## 后果

- 不会再出现“无成本版本也能路由”的假通过；
- `costFen` 在未配置金额时仍为 0，但不会绕过版本校验；
- 号源级成本优先、渠道级兜底，渠道级成本版本不会再被 `eq(source_no)` 误排除。
