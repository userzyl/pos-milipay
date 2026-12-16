# 技术债台账（docs/ai/tech-debt.md）

> 依据 `rules/05-文档与记忆位置.md`（技术债 SSOT）与 `rules/03-项目约束.md`（持久层/测试/契约）、`rules/04-本项目禁止项.md`。
> 原则：存量挂账、只减不增；新增违反必须当轮记录并给出迁移方向。最后更新：2026-12-13。

| ID | 类别 | 内容 | 影响 | 状态/去向 |
|---|---|---|---|---|
| TD-01 | 持久层 | 全仓普遍使用 `Query<>`/`Update<>` 条件构造与 `.last()`（与 rules/03「SQL 只写 mapper.xml」不一致） | 架构门禁未覆盖 | **基线+守卫已落地**：`docs/ai/persistence-baseline.json`（129 文件/805 处冻结）、`scripts/check-persistence-baseline.mjs`（本地 PASS，新增文件必须 0）；整体重构待排期，CI 接线待授权 |
| TD-02 | 接口口径冲突 | 分页上限：rules/03 = 1–100；09/S10 = 200 | 两标准冲突 | **已裁决 2026-12-13：按 rules/03 = 100**。`PageResult.MAX_PAGE_SIZE=100`、LogQuery/DirectMerchant 局部上限改 100、相关测试断言同步；业务文档（12/27 号）本就写 100，无文档改动 |
| TD-03 | 契约漂移 | 本轮多次扩展契约（`RouteApi` v3→v4、`TradeQueryApi.reconLines`、`ChannelQueryApi.firstEffectiveSource`、`ReconBillApi`、`ChannelAdapterCacheApi`、`SplitReverseApi` 语义更新等） | 静态+运行时门禁 | **已闭环**：`openapi-v1.json` 与 `permission-snapshot.json` 已按运行实例重新生成；`verify-openapi-snapshot`（423 ops，0 diff）、`check-openapi-fields`、`check-permission-snapshot`（403 codes/423 ops）全绿（2026-12-13 12:5x） |
| TD-04 | 文档基线断链 | rules/05 引用两个已删除文件 | 基线引用失效 | **已裁决并处置**：rules/05 两行改为“已退役”，`rules/08` 追加 2026-12-13 变更记录；registry 未收录这两个文件，无需删行 |
| TD-05 | 渠道实现 | 微信/支付宝官方账单文件格式未核实（09 §4.4 N 项），对账解析暂用自约定 CSV（格式不匹配即 FAILED+告警，不静默错账） | 真实账单联调前不可用 | **NOT_RUN**：待官方文档/样本，补 Parser |
| TD-06 | 运行时验证 | `enforce=true` 业务冒烟 | 运行时行为未实证 | **本轮实测**：真实启动 APP_READY；401（管理端无令牌）/415（表单端点发 JSON）/200（health）PASS；微信回调无凭证为设计内 503；业务写链路未打（需测试令牌） |
| TD-07 | 多实例 | 适配器缓存为进程内单例（本轮已接线轮换失效），多实例部署下跨节点失效未实现 | 多实例轮换后旧凭证最长存活至 TTL | **待排期**：引入共享失效（广播/短 TTL） |
| TD-08 | 启动/门禁缺口（已修复） | 真实启动暴露 3 类单测未覆盖缺陷：① `DisputeCaseRepositoryImpl` 与 pay-reverse 同名 Bean 冲突；② `DirectMerchantServiceImpl`/`ApprovalGateServiceImpl` 多构造未标 `@Autowired`；③ `DualConfirmationController` 三端点缺权限码（F-02 启动校验拦截）。另修复权限快照脚本对全限定注解不识别、一码多接口 25 个码拆分。 | 应用无法启动 / CI 快照任务必红 | **已修复闭环**：Renamed（Recon 前缀）、补注解、补权限码 V111/V112/V113；APP_READY + 三项门禁全绿（12:55） |
| TD-09 | 异常映射（已修复） | 表单回调端点收到 JSON 时 HttpMediaTypeNotSupportedException 落到 500 | 客户端拿到 500 而非 415，误导排障 | **已修复**：GlobalExceptionHandler 增 415 映射（PARAM_INVALID）+ 单测；冒烟复验 415 |

## 自检记录（rules/12.3 每 2 小时）

| 时间 | 偏离指令/边界 | 触发暂停条件 | 三栏/证据最新 | 未完成已有问题 | 处置 |
|---|---|---|---|---|---|
| 2026-12-13 13:20 | 无代码偏离（分页改 100 按裁决；CI 守卫接入经 L3 授权） | 否 | 是（全量回归 13:19:07 + 三守卫 PASS） | TD-05（官方账单格式）/TD-07（多实例）仍挂起 | 已记录；TD-01 基线+CI 守卫落地，TD-02/TD-04 已裁决处置 |
