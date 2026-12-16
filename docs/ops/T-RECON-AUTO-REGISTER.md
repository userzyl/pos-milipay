# T-RECON-AUTO-REGISTER 差异已登记自动出口 处置手册

> 任务等级：P2｜告警规则：`RECON_AUTO_REGISTER`｜来源：25-定时任务与运维作业

## 触发与输入
- 触发：超 24h TO_MANUAL 差异落已登记
- 输入：recon_diff.status/pool_type/deadline_at

## 三步处置
1. 查看看板执行记录与失败原因。
2. 只落 RESOLVED+REGISTERED，不改金额、不进入已调账
3. 需要重跑时按任务类型约束执行，保留操作人与原因。

## 失败处置
更新失败隔离并告警

## 升级条件
批量异常升级对账负责人
