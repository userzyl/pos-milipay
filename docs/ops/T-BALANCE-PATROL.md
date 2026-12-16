# T-BALANCE-PATROL 每日余额巡检 处置手册

> 任务等级：P0｜告警规则：`ACCOUNT_IDENTITY_BROKEN`｜来源：25-定时任务与运维作业

## 触发与输入
- 触发：每日巡检前一日账户流水推演
- 输入：account_flow、daily_balance_check

## 三步处置
1. 查看看板执行记录与失败原因。
2. 不平记入 daily_balance_check 并阻断当日结算
3. 需要重跑时按任务类型约束执行，保留操作人与原因。

## 失败处置
巡检异常按失败告警；不得跳过账户

## 升级条件
任一账户不平立即升级
