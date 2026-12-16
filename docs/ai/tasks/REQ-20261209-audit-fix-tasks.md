# REQ-20261209 审计修复任务表（P0 范围）

> 状态源：本文件。状态只由验证结果推动（待开始 / 进行中 / 已完成 / 阻塞 / 取消）。
> 验证证据格式：命令 + 输出摘要 + 时间。

| ID | 模块 | 任务 | 验收（输入→输出） | 依赖 | 状态 | 验证证据 | 时间 |
|---|---|---|---|---|---|---|---|
| T01 | pay-settle | P0-04 minCap 任一授权为 null 即 0 | `minCap(null,3000)=0`；缺失授权时 apply 拒绝 | — | 已完成 | `SplitServiceTest` 5/5 通过；全仓 `mvn test` | 2026-12-10 |
| T02 | pay-channel | P0-06 导出删成本列并清理成本链路 | 渠道/号源导出行不含 `cost_fen/cost_version_no` | — | 已完成 | `ChannelExportDataApiTest` 4/4 通过 | 2026-12-10 |
| T03 | pay-adapters | P0-01 微信查单/关单/probe 走 partner | partner path/body 正确，直连不变 | — | 已完成 | `WxPayAdapterPartnerPathTest` 4/4、`WxPayAdapterPartnerTest` 6/6 | 2026-12-10 |
| T04 | db | P0-02 MICROPAY partner path→codepay | V66 幂等 UPDATE，唯一键命中 | — | 已完成 | 静态核对（未连库执行） | 2026-12-10 |
| T05 | pay-merchant | P0-21 服务商停用归属校验 | SP 只能停用名下商户；拒绝零作业单 | — | 已完成 | `DeactivationServiceTest` 24/24 | 2026-12-10 |
| T06 | pay-contracts + pay-govern + pay-reverse + pay-settle + pay-merchant | P0-14/P0-22 六闸跨域求值 + 商户注销接闸 | 请求体 passed 不能绕过；六闸不全不 CLEARED | T05 | 已完成 | `CancellationGateServiceImplTest` 9/9、`DeactivationServiceTest`、`ReverseGateQueryServiceTest` 3/3、`SettlementGateQueryServiceTest` 4/4 | 2026-12-10 |
| T07 | pay-govern | P0-12 哈希链写入统一 + 空 hash 判定裂 | 公告/生命周期写入带链；空 hash → intact=false | — | 已完成 | `LogQueryServiceTest` 11/11、`AnnouncementServiceTest` 10/10、`DataLifecycleActionServiceTest` 6/6 | 2026-12-10 |
| T08 | pay-contracts + pay-govern + pay-route | P0-20 路由灰度接线 | 分桶确定性；ROLLED_BACK 放行；无 govern 行为不变 | — | 已完成 | `RouteEngineServiceImplTest` 6/6 | 2026-12-10 |
| T09 | pay-settle | P0-08 结算时点接线 | 计算接口走 ByTiming；无交易/未到点拒绝 | — | 已完成 | `SettleTimingIntegrationTest`、`SettleDerivationLastTradeDateTest` 3/3 | 2026-12-10 |
| T10 | pay-trade | T-18/T-19 执行器 | UNKNOWN 只扫 UNKNOWN；过期单先查后关 | — | 已完成 | `TradeJobExecutorsTest` 3/3 | 2026-12-10 |
| T11 | pay-channel | T-31/T-32 执行器 | 健康巡检告警（不评分）；证书 30/15/7 + 过期停用 | — | 已完成 | `SourceAlertJobExecutorsTest` 5/5 | 2026-12-10 |
| T12 | pay-govern | 连续 2 败 P0 告警 | 两次 FAILED 告警一次；单次不告警 | — | 已完成 | `JobExecutionServiceTest` 5/5 | 2026-12-10 |
| T13 | db | V67 无执行器任务 DISABLED（32 项） | 8 项有执行器保持 ENABLED | T10/T11 | 已完成 | 静态核对（未连库执行） | 2026-12-10 |
| T14 | all | 全量回归 + 架构门禁 | `mvn -B test` 全绿（含 ArchitectureTest） | T01–T13 | 已完成 | `.\mvnw.cmd -B test` → BUILD SUCCESS（pay-govern 326 / pay-boot 163，0 失败）；2026-12-10 | 2026-12-10 |
| T15 | all | 打包 | 各模块 jar 可产出；pay-boot repackage 可执行 | T14 | 环境阻塞 | 各模块 jar 成功；pay-boot.jar 被运行中进程占用，repackage 失败（非代码问题） | 2026-12-10 |
