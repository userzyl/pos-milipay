# T-PAYOUT-ARCHIVE 划付归档（5 年） 处置手册

> 任务等级：P2｜告警规则：`PAYOUT_ARCHIVE`｜来源：25-定时任务与运维作业

## 触发与输入
- 触发：每日推进到期划付单归档状态
- 输入：payout_order.archive_status/archive_due_at

## 三步处置
1. 查看看板执行记录与失败原因。
2. 只推进 PENDING→ARCHIVED，不删除记录
3. 需要重跑时按任务类型约束执行，保留操作人与原因。

## 失败处置
更新失败隔离并告警

## 升级条件
连续失败升级财务
