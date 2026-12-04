# P2-04 路由核心切片证据

> 环境：Compose MySQL `mili_pay_platform`；样例渠道/号源/权重验收后清理。

## 1. 已实现

- 3 张表 PO/Mapper：route_rule、route_weight、degrade_switch。
- `RouteSelector`：状态→额度→场景→权重→成本五步；成本只校验，不做选择器；权重按 requestKey 哈希加权（禁止轮询）；四分因 `ALL_CHANNEL_UNAVAILABLE/ALL_QUOTA_EXHAUSTED/ALL_SCENE_NOT_OPEN/ALL_WEIGHT_ZERO`。
- `RouteEngineService implements RouteApi`：ChannelQueryApi 取快照 + 规则目标过滤 + 权重 + 降级开关；不写交易表。
- 管理接口：规则/权重/降级查询与保存、恢复、决策调试。
- `route_decision_log` 仍由 pay-trade 写（P2-07），路由不写。

## 2. 验收

| 场景 | 结果 |
|---|---|
| 样例 S1（EFFECTIVE/额度 100000/健康 90/场景 NATIVE/权重 100） | decide ok=true，selected_source=S1，candidates/weight=100 |
| 渠道降级（CHANNEL/WXPAY） | ok=false，reason=ALL_CHANNEL_UNAVAILABLE，eliminated STATUS/DEGRADED |
| 权重列表 | 返回 S1 weight=100 |

- 3 个路由单测（五步淘汰、四分因、确定性加权）；全量 **117 个，0 失败**。

## 3. 未完成/限制

- 成本校验当前只拒绝负成本；真实成本版本存在/生效校验、商户四层限额、监管/渠道限额拼接待 P2-04 后续与 P2-10 接入。
- 维护窗口仅由降级开关/状态体现，未逐条读取 `channel_maintain_window`。
- 灰度双跑、死规则检测、热点隔离/限流未实现。
- 真实渠道决策仅用 ChannelQueryApi 快照，无 sandbox/mock 业务实现；路由本身不依赖外部渠道。
