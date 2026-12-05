# P2-13 定时/运维任务 证据（核心切片）

> 日期：2026-12-04
> 结论：**任务执行记录、分片记录、重跑纪律完成**；38 项任务的实际调度、cron、幂等键、失败重试与告警未实现。

## 1. 交付

| 项 | 内容 |
|---|---|
| 数据层 | `job_record`、`job_shard` PO/Mapper |
| `JobService` | `start` 防同任务并发、写执行记录与分片；`finish` 落条数/失败数/耗时；`rerun` 新建记录不覆盖历史 |
| 重跑纪律 | 资金类 T-01～T-10 必须不同人审批；完成 1 小时内二次重跑需审批；T-11 对账与 T-35～T-38 归档/日切类禁止原地重跑 |

## 2. 测试

```text
JobServiceTest 5 个全绿：资金重跑无审批拒绝、同人审批拒绝、有审批通过、
对账禁止重跑、1 小时内非资金重跑需审批、超 1 小时免审批
全仓 241 个执行用例 0 失败
```

## 3. 缺口

- 38 项任务的实际执行器、cron、分片参数、幂等键、失败重试、告警未实现。
- 未接 XXL-JOB；未做任务看板/重跑权限接口。
- 日切/封账状态源未接入，当前只按任务编码静态禁止。

## 4. 38 项任务登记与接口（补充）

- `JobRegistry` 登记 T-01～T-38（类别、是否资金、分片维度、建议 cron），单测校验 38 项与 10 项资金任务。
- `/v1/admin/job/definitions`、`/start`、`/finish`、`/rerun` 平台域接口。
- OpenAPI 快照更新为 **87 paths / 95 operations**。
- 仍未接 XXL-JOB 执行器，登记不等于任务已运行。

## 5. cron 校验与分片计划（补充）

- `JobShardPlanner`：Quartz CronExpression 校验；SINGLE/CHANNEL/TENANT/MOD 分片计划，分片数 1..64。
- 4 个单测：38 项 cron 全部合法、单实例、MOD 确定性、非法分片数拒绝。
- 实际执行器/XXL-JOB 仍未接入。

## 6. 实际执行器框架与 T-21（补充）

- `JobExecutor` SPI（pay-contracts）；`JobExecutionService` 按 jobCode 找执行器、写 job_record，无执行器显式 FAILED。
- 已实现 T-21 异常池巡检执行器（trade），调用 `AbnormalPoolService.autoCloseExpired`。
- `/v1/admin/job/execute`；2 个单测。
- XXL-JOB 调度器/其余 37 项执行器仍未接入。
