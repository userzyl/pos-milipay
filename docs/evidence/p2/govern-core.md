# P2-12 pay-govern 治理与 SaaS 证据（核心切片）

> 日期：2026-12-04
> 结论：**串行审批、配置发布/回滚、能力位校验核心完成**；工单/任务/告警/导出/销毁/公告、SaaS 订阅/账单/用量、租户六态编排未完成。

## 1. 交付

| 项 | 内容 |
|---|---|
| 数据层 | `approval_order`、`approval_node`、`config_item`、`config_version`、`saas_plan`、`saas_entitlement` PO/Mapper |
| `ApprovalService` | 草稿→审批中→通过/驳回→已执行；串行节点；驳回必须填意见；通过只发状态，业务执行后 markExecuted |
| `ConfigService` | 分层配置发布写 `config_version`（before/after）；一键回滚恢复 before 并标记，已回滚不可重复 |
| `EntitlementService` | `enabled=0/未生效` 返回 `CAPABILITY_NOT_ENABLED`；配额型能力位超限拒绝 |
| 配置 | `pay.govern.enabled` + 平台库 Mapper 扫描 |

## 2. 测试

```text
GovernCoreTest 6 个全绿：串行推进、最后节点通过、驳回必填意见、
配置回滚、能力位未开通、配额超限
全仓 236 个执行用例 0 失败
```

## 3. 缺口

- 审批：会签/或签、金额阈值、超时升级、审批事件投递未做。
- 配置：热更新边界、冲突检测、高危配置强制审批未做。
- SaaS：订阅/用量/账单/争议/能力位授予流程未做；`saas_plan` 仅数据层。
- 租户六态：需经 `IdentityApi` 读写 T-131，当前未接。
- 工单/任务看板/告警/导出/销毁/公告/报表未做。

## 4. SaaS 订阅/用量/账单（补充）

- `SaasService`：单租户仅一个 ACTIVE 订阅；用量记录规则版本；账单 payable=amount−discount、同租户账期唯一、缴费状态机。
- 订阅/用量/账单 PO/Mapper 走 tenant 会话。
- 4 个单测；租户六态、工单告警、账单争议/红冲未做。

## 5. 租户六态（补充）

- `TenantLifecycleService`：TRIAL→ACTIVE→ARREARS→FROZEN→CLOSED，CAS 版本迁移；注销必须填原因并写 `purge_due_at=+180d`。
- 冻结/注销停新增交易，退款/查询/对账/结算恒可用。
- 4 个单测；工单/告警/审批编排未做。

## 6. 工单/告警（补充）

- `TicketAlertService`：工单五态、首响/解决分开记、P0–P3 SLA 判定；告警触发/认领/恢复留痕。
- `/v1/admin/govern/tickets`（GET/POST）、`/alerts`（GET）、`/alerts/ack`（POST）。
- 3 个单测；OpenAPI 更新为 **104 paths / 113 operations**。

## 7. 账单争议作废（补充）

- `SaasService.voidBill`：争议时原账单只置 VOID、金额不变，已支付不可作废；后续新账期/调账单重开。
- 1 个单测；红字账单/替代单流程未做。
