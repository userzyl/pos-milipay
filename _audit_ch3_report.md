# 审计报告：第 5/6/7/14/15/18 章 需求 vs 前端代码（audit-ch3）

只读审计，未改动任何代码，未做 git 操作。范围 `pay-web`（op/sp/mch/dm）。
判定口径：`真实现` 必须有 页面 → api 函数 → fixtures 路由 完整链；`假实现` = 有入口但落不了库或写操作缺失；`完全缺失` = 无入口。

---

## 一、缺口总表

| 编号 | 需求条目（节号+关键词） | 判定 | 证据（文件:行 / 函数） | 缺什么 |
|---|---|---|---|---|
| 5.1-A | §5.1 A 商务开通六步 | 真实现 | `apps/op/src/views/merchant/SpOnboardView.vue:110-217` → `api/sp-onboard.ts:78-121` → `api/fixtures/sp-onboard.ts:71-159` | 前置三件为布尔勾选，无合同/费率确认书单据对象 |
| 5.1-B | §5.1.1 自助注册→TRIAL→转正 | 真实现 | `apps/sp/src/views/register/RegisterForm.vue:64` → `api/partner-onboard.ts` → `fixtures/onboard.ts:84,125,133` | "不能收真钱"仅文案；`sandbox_only` 只读 |
| 5.2 | 合同台账（三类模板/版本/30-15-7 预警） | 完全缺失 | 全仓无合同对象（`grep 合同` 仅 onbaord 表单与费率页文案） | 无合同页、无到期预警、无禁新增闸门 |
| 5.2 | 保证金四栏 + 缴纳/冻结/抵扣/退还 | 假实现 | `apps/op/src/views/finance/DepositsView.vue:10-24` 仅文案 + 列表；`api/settle.ts:278-295` 仅 `GET /mch/guarantee` + `POST` flow | 无"应缴/实缴/可用/冻结"四栏视图、无双人复核、无 `shortfall=0` 拦截前端 |
| 5.2.1 | 结算账户验真五步 | 完全缺失 | 全仓无 settle-account 页面/接口 | 户名一致性/四要素/小额打款/双人/T+1 全无 |
| 5.3 | 代理三级 + 四条校验 | 真实现 | `apps/op/src/views/sp/rate/AgentProfitPanel.vue:47-58,119-155` → `api/rate-rules.ts checkAgentChain` → `fixtures/rate.ts saveAgentChain` | — |
| 5.3 | 分润发放（打款/抵扣，禁"转余额"） | 假实现 | `apps/op/src/views/finance/ProfitsView.vue:132-266` 调 `billProfit/confirmProfit`；fixtures 仅 `GET /v1/admin/settle/profits`（`fixtures/routes.ts:934`） | `settle/profit/bill`、`settle/profit/confirm` 无 fixture；无"抵扣欠款"分支、无失败重试 3 次后转人工 |
| **5.4** | **§5.4 服务商清退 `CLEARED`** | **完全缺失** | `apps/op/src/views/merchant/ServiceProvidersView.vue:114-132` review 只切 `ENABLED↔DISABLED`；`:166` `CLEARED` 仅作筛选值；全仓无清退动作 | 清退入口、六道闸门（§5.5.6）、退出清算表（§5.5.8）、平台财务承接人 |
| 5.4 | 停用后能力位（应 6 项） | 假实现 | `apps/op/src/views/merchant/DeactivateView.vue:272` → `deactivate/DeactivateAbilities.vue`；`api/deactivate.ts:62-71` 只有 4 项 | 缺"在途处理""记账与结算"两项，与 §5.4/§14.3 六项口径不一致 |
| 5.5.1 | 停用六步固定顺序 | 假实现 | `api/deactivate.ts:17-59` 六步是"申请/影响面/在途/承接/审批/执行"，与需求"①冻结入口 ②在途作业 ③未收敛兜底 ④承接人 ⑤报备去留 ⑥只读"**步骤语义不同**；`DeactivateView.vue:129` 按 `current_step` 顺序号推进 | ③强制终态申报、⑤报备去留、⑥只读白名单三块无界面 |
| 5.5.4 | 报备逐号源清单（7 字段） | 完全缺失 | `grep 报备` 仅 `deactivate/DeactivateChain.vue:12,59` 文案 | 号源/子商户号/存量/报备决定/期限/责任、保留期 90 天下限 |
| 5.5.5 | 未收敛兜底 + 强制终态申报 | 完全缺失 | 无页面、无接口 | 双人复核、渠道证据、T+30 时限、凭证挂原单 |
| 5.5.8 | 退款准备金 / 退出清算表 / 长期悬案台账 | 完全缺失 | 无 | — |
| 5.5.9 | 商户转签承接（三方确认） | 完全缺失 | 无转签对象 | 三方确认、重新进件、在途归属、历史不追溯 |
| 5.6.1 | 服务商新建（信用代码全局查重） | 假实现 | `api/fixtures/routes.ts:615-633` 有 `POST /admin/sp/create` 且真查重，但**全仓无 api 函数、无页面调用** | 前端无新建入口（入驻页走 onboard 路径，非 §5.6.1 档案新建） |
| 5.6.1 | 编辑 / 禁删 / 字段级留痕 | 完全缺失 | 无编辑入口 | 主体信息/结算账户/费率/保证金专用流程分流 |
| 5.6.2 | 服务商列表 11 列 | 假实现 | `ServiceProvidersView.vue:49-56` 仅 6 列 | 缺套餐、归属商务、商户数、在线号源数、保证金余额、待办数、创建时间；筛选仅状态+关键字（缺套餐/商务/区域/时间/待办/保证金不足）；无排序 |
| 5.6.3 | 子账号/角色/数据域 | 假实现 | `apps/sp/src/views/PartnerStaffView.vue` 全文件无 create/edit/disable 按钮；`api/partner-ext.ts:200-205` 仅 `GET staff` / `GET roles` | 服务商侧子账号 0 写操作；op 侧 `govern/AccountsPanel.vue`、`RolesPanel.vue` 亦只读（`createAccount`…`deleteRole` 全仓 0 调用） |
| 5.6.4 | 服务商侧资质/协议台账 | 假实现 | `apps/sp/src/views/PartnerQualificationsView.vue:88` 仅 GET | 无协议对象、无到期清单导出、无渠道一致性告警 |
| 5.7.3 | 调价五步 | 真实现 | `apps/op/src/views/sp/rate/RateChangeDrawer.vue:112-170`（试算→提交）→ `api/rate.ts:160,186` → `fixtures/rate.ts`；生效/回滚 `rate/PendingRateList.vue:49-101` → `rate/effect|rollback`（`fixtures/routes.ts:465,481`） | 第 5 步"快照"仅文案；"审批"节点与审批中心未联动校验 |
| 5.7.5 | 服务商自助调价区间（不静默截断） | 真实现 | `apps/sp/src/views/rate/PartnerRateForm.vue:33-58` → `api/partner-ext.ts:168` → `sp/api/fixtures/routes.ts:635`（越界 rejected） | — |
| 5.7.6 | 批量调价整单拒绝 / 回滚生成新版本 / 待生效冲突 | 真实现 | `apps/op/src/views/sp/rate/BatchRateForm.vue` → `rate/batch`；`RateChangeDrawer.vue:220` has_pending 冲突提示 | — |
| 6.3 | 进件七步 | 假实现 | `apps/op/src/views/merchant/ApplymentsPanel.vue:36-44` 用 6 个自定义状态 `SUBMITTED/REVIEWING/REPORTING/SUPPLEMENT/APPROVED/ACTIVATED` 任选跳转 | 无①资料校验/②渠道提交/③24h 二维码/④72h 扫码/⑤轮询/⑥子商户号/⑦应用绑定的七步语义；无"卡在谁/卡多久"停留态 |
| 6.4 | 自助进件六项能力 | 完全缺失 | `grep "OCR|识别"` 0 结果；`platform_explain` 仅类型定义（`api/merchant.ts:39`）未渲染；补件仅枚举 `SUPPLEMENT` | ①存草稿 ②证照识别人工确认 ③进度可见（仅 `apply_step` 列） ④双层驳回（渠道原文+平台解释） ⑤只补被驳回项 ⑥资料版本留存 |
| 6.5 | 防重四要素 | 完全缺失 | `api/mch-create.ts:99-107` 仅"同服务商内执照唯一" | 商户名称、渠道名称、原归属服务商、原号源+子商户号四项提示 |
| 6.6 | 变更四类 | 假实现 | `apps/sp/src/views/MerchantActionForm.vue:36` `CHANGE_TYPES=['SUBJECT','SETTLE_ACCOUNT','RATE','STORE']`；`apps/mch/src/views/MchProfileView.vue:31` 同枚举 | 仅一个下拉 + 材料引用，无分类字段/生效时点/结算账户五项验真；op 端商户无变更入口 |
| 6.8 | 门店/终端/收款码 | 假实现 | `apps/mch/src/views/MchQrCodesView.vue:87-98` 仅 GET + 查看码；`api/qrcode.ts:35` 仅 GET；`QR-FIX-*` 编号约定在 `api/qrcode.ts:7-8` | 无批量生成、无停用（即时生效提示）、无动态码；op 端无门店/终端页 |
| 6.9 | 风险动作三件 | 假实现 | `apps/op/src/views/risk/RiskDispositionPanel.vue:160-179` 有 scope/scope_value/deadline 表单 → `api/risk.ts:232` `POST /risk/disposition` | 该接口**无 fixture**（`risk/disposition` 0 处）→ 提交必 404；"限制新增(商户/号源/应用)""单笔限额减半""解除限制"三档未枚举；deadline 非必填 |
| 6.10 | 注销四步 + 六道闸门 | 完全缺失 | 间连无注销入口（`MerchantsView.vue` 仅启停）；`CLEARED` 仅筛选值 | 导出→删除→销毁→出证明、六道闸门、司法保全阻断（仅直连 `DmCloseSection.vue:19` 有文案） |
| 6.11.1 | 新建两条合法路径 | 真实现（仅①步，自述边界） | `apps/op/src/views/merchant/mch/MchCreatePanel.vue:76` → `api/mch-create.ts:105` → `api/fixtures/mch-create.ts`（真拦执照重复 + 禁入类目） | ②–⑦ 依赖渠道，模块头 `mch-create.ts:4-24` 已明示不做 |
| 6.11.2 | 商户列表 9 列 + 多筛选 + 四套视图 | 假实现 | `apps/op/src/views/merchant/MerchantsView.vue:82-91` 8 列 | 缺渠道报备状态（逐渠道）、费率版本、KYC 状态、待办数；筛选仅状态 |
| 6.11.3 | 批量审核/停用/导出 | 完全缺失 | 无批量入口（仅 `ExportButton` 单条导出） | 批量必须在途逐笔确认 |
| 6.12 | 资质台账 + 30/15/7 预警 + 类目联动 | 真实现 | `apps/op/src/views/merchant/QualificationsView.vue:82,109` → `api/qualification.ts:38,62,70` → `api/fixtures/routes-ext.ts:542-578`；`evaluateCategoryGates()` 真算 | 上传 `submitQualification` **0 调用**；无版本历史下钻 |
| 6.12.4 | 换证版本留存可回溯 | 假实现 | `merchant/qualification/QualificationTable.vue:52` 只有 version 数字列 | 无版本对比/历史列表 |
| 7.1.1 | 直连五步建档 + 归属哨兵 0 | 真实现 | `apps/op/src/views/merchant/dm/DmCreateWizard.vue` → `DmStepArchive/Sign/Settle/Capability/Admin.vue` → `api/dm-admin.ts:77-167` → `api/fixtures/dm-admin.ts:144-284`；`checkOwnerSentinel()` 真拦 | — |
| 7.1.2 | 直连列表 9 列 + 筛选 | 假实现 | `apps/op/src/views/merchant/DirectMerchantsView.vue:64-77` 7 列 | 缺协议到期日、风险等级、KYC、待办数；筛选仅状态+关键字（缺签约渠道/协议到期/结算状态/合单） |
| 7.1.3 | 编辑五类字段边界的落地 | 假实现 | `dm/DmEditPanel.vue:54` 只调 `updateDirectCommon`；`editPolicy()`（`dm-admin.ts:183-216`）仅返回文案 | 主体/结算账户/签约/费率四类无发起变更流程，只有说明文字 |
| 7.1.4 | 停用（关合单）/恢复/注销 | 真实现 | `dm/DmDeactivatePanel.vue:67-138` → readiness/deactivate/recover/close（`fixtures/dm-admin.ts:317-390`） | 六道闸门合并成一个 readiness，未逐项列清金额与归属人 |
| 14.0 | 租户生命周期 TRIAL/ACTIVE/ARREARS/FROZEN/CLOSED/REJECTED | 假实现 | `apps/op/src/views/saas/TenantsView.vue:115-126` 唯一动作是注销 `closeTenant`；`fixtures/routes.ts:1272` 有 `POST /tenants/degrade` 但**全仓无 api 函数**；`tenants/close` 无 fixture | 无状态迁移（转正/冻结/解冻）入口；无 L0–L4 映射；无"升 L4 人工确认"；无"转正必须生成套餐授予记录"校验 |
| 14.1 | 套餐六维配置 | 假实现 | `apps/op/src/views/saas/PlansView.vue:104-117`（表单 `PlanForm.vue` 六维字段齐）→ `api/saas.ts:77 savePlan` → `POST /v1/admin/govern/plans` **无 fixture**（仅 GET `routes.ts:1169`） | 保存必 404；无"降级前超限清单"、无"降级不回收已产生数据"提示 |
| 14.2 | 账龄、催收、L1–L4 分级停机 | 完全缺失 | fixtures 有 `arrears_days`/`degrade_level`（`routes.ts:1219-1260`）但 `TenantsView` 不展示；无账龄页 | 账龄分布视图、到期前 7 天提醒、催缴触达留痕、L1–L4 停什么/保留什么 |
| 14.3 | 停机永不停四件事 | 假实现 | `merchant/deactivate/DeactivateAbilities.vue` 有 4 项；租户停机侧无任何展示 | L4 场景下四大能力位展示；"按能力位而非模块"判定无可视化 |
| 14.4 | 用量采集/出账/争议/开票 | 假实现 | `apps/op/src/views/saas/BillsView.vue` 仅列表+详情+确认支付（`markBillPaid`，`bill/paid` 无 fixture）；`GET bills` fixture 恒 `ok([])`（`routes.ts:1287`） | 无用用量明细（全仓 `usage` 0 处）、无账龄、无争议单、无调整单、无"规则版本随用量落库"展示 |
| 14.5 | 续约 90/30/7 + 自动续费 | 假实现 | `apps/op/src/views/saas/RenewalsView.vue:95` 只 `fetchRenewals`/`fetchRenewalDetail`（后者无 fixture），无任何动作按钮 | 健康检查清单、续约动作、自动续费勾选/取消/扣款留痕 |
| 14.6 | 营销增值（P2） | 完全缺失 | 全仓无优惠券/积分/储值 | P2，可后置（标注） |
| **15.1** | **审批"通过≠执行"两步** | **假实现** | `apps/op/src/views/govern/ApprovalsPanel.vue:60-77` 只有 decide；`api/approval-execute.ts:101 executeApproval` **全仓 0 调用**（grep 仅定义 + test）；`canExecute/executeHint/fetchApprovalRecords` 同样 0 调用 | 无 `APPROVED→EXECUTED` 执行按钮与回写结果；七类+扩展单据未枚举；会签/或签/转办/4h 升级无 |
| 15.2 | 代操作 + 只看模式 | 完全缺失 | `grep "代操作|被代理租户|只看模式"` 在 `apps/*/src` 0 结果；只有 `readonly` 权限位 | 双人复核、原因必填、单次 24h、资金不得代操作、日志双字段、进入退出各记日志 |
| 15.3 | 配置中心四层 + 一键回滚 | 假实现 | `apps/op/src/views/govern/GovernConfigPanel.vue:140-174` 只读表；`api/govern.ts:92` 仅 GET（:78 注释自述无写） | 四层"环境→租户→渠道→场景"语义无、"可热更/须发版"标注无、变更留痕无、一键回滚无、灰度/双跑无 |
| 15.4.2 | 任务定义增删改查 | 真实现 | `apps/op/src/views/govern/JobDefinitionsView.vue:70-120` → `api/job-definition.ts:56-99` → `fixtures/routes.ts:1442-1473`（create/update/status 均有） | 复制走 `job/definition/copy` **无 fixture**；无导入导出 |
| 15.4.3 | 执行看板 / 手动触发 / 重跑 / 冻结期 | 假实现 | `apps/op/src/views/govern/GovernJobPanel.vue:30,101,224` 调 `startJob/rerunJob/finishJob`，三条接口**均无 fixture**（`job/start|rerun|finish` 0 处） | 执行看板必 404；无"1 小时内第二次重跑须审批"前端闸门；冻结期仅 `JobRules.vue:42` 文案 |
| 15.5 | 告警 P0–P3 / 值班 / 工单五类 SLA | 假实现 | `apps/op/src/views/govern/GovernAlertPanel.vue:23-93` → `api/govern.ts:152-177`；`/v1/admin/govern/alerts` **无 fixture**（仅 `tickets` 有，`routes.ts:1420`） | 告警列表必 404；无值班主备、三级升级、五类首响/解决时长计时 |
| 15.6 | 日志 8 类 + 统一检索 + traceId 链路 | 真实现（除链校验） | `apps/op/src/views/govern/LogsCenterView.vue:118` → `api/log.ts:141,159,182` → `fixtures/log.ts` + `routes.ts:1503-1552`；`LOG_TYPE_META` 8 类齐 | — |
| 15.6.4 | 哈希链校验 | 假实现 | `api/log.ts:171` 请求 `/v1/admin/logs/verify-chain`，fixture 是 `/v1/admin/logs/chain-verify`（`routes.ts:1517`） | **路径不一致 → 必 404**，`LogsCenterView.vue:118` 的链校验永远失败 |
| 15.6.1 | 导出审计（人/用途/行数/哈希/下载次数） | 假实现 | `apps/op/src/views/govern/ExportsView.vue` + `POST /v1/admin/export/{type}`（`routes.ts:1552`）返回固定任务 | 无导出审计记录、无用途填报、无哈希/下载计数 |
| 18.1 | 四端页面结构 | 见第二节 | — | 多页缺 |
| 18.2 | 交互硬规则 | 部分满足 | 二次确认广泛（`window.confirm`）；空状态有场景文案 | "金额由服务端下发"随收银台归档未落地 |
| 18.3 | P0 项实现 | 无法逐条勾对 | 本章只给条数（P0 27 / P1 21 / P2 3），条目明细在 `01-产品业务层/03-业务规则总纲.md` | 建议主理人补条目明细后另做一次 P0 逐条核对 |

---

## 二、§18.1 页面总账对照表（需求页 vs 代码页 vs 状态）

### 平台运营端（op）

| 需求页组 | 需求页 | 代码页 | 状态 |
|---|---|---|---|
| 渠道与号源 | 通道商 | — | **缺失**（`ChannelsView.vue` 无通道商维度） |
| | 渠道（新建/编辑/上下线） | P-OP-17 `channel/ChannelEditView.vue` | ✅ |
| | 号源详情五页签 | P-OP-12 `channel/SourcesView.vue:110-119,667` | ✅ |
| | 成本版本 | 仅新建表单字段（`ChannelCreateForm.vue:185`） | 部分（无台账页） |
| | 号源分配视图 | P-OP-19 `channel/AllocationView.vue` | ✅ |
| | 渠道进件与子商户号映射台账 | P-OP-20 `channel/MappingsView.vue` | ✅ |
| | 授权令牌与证书台账 | P-OP-21 `channel/CredentialsView.vue` | ✅ |
| | 接口配置与联调清单 | P-OP-22 `channel/IntegrationView.vue` | ✅ |
| 服务商 | 档案 | P-OP-02 `merchant/ServiceProvidersView.vue` | 弱（6/11 列，无编辑/清退） |
| | 合同 | — | **缺失** |
| | 保证金 | P-OP-34 `finance/DepositsView.vue` | 部分（无四栏） |
| | 代理 | 仅费率中心"代理分润"页签 | 部分（无代理主体管理） |
| | 分润规则与费率配置 | P-OP-23 `sp/RateCenterView.vue` | ✅ |
| | 子账号与角色 | `govern/AccountsPanel.vue`、`RolesPanel.vue` | 假（只读） |
| 商户 | 进件审核 | `merchant/ApplymentsPanel.vue`（P-OP-03 内） | 部分（状态机不符 §6.3） |
| | 资料版本 | — | **缺失** |
| | 费率 | P-OP-23 商户费率页签 | ✅ |
| | 应用密钥 | — | **缺失** |
| | 门店终端 | — | **缺失** |
| | 资质台账 | P-OP-25 `merchant/QualificationsView.vue` | ✅（无上传） |
| 账号管理（建号/停用/重置/交接） | 建号… | `govern/AccountsPanel.vue` | **假**（0 写操作，`createAccount` 等 5 个函数 0 调用） |
| 角色与权限管理 | — | `govern/RolesPanel.vue` | **假**（0 写操作） |
| 直连商户 | 建档/编辑/停用/注销 | P-OP-04 `merchant/DirectMerchantsView.vue` | ✅ |
| 路由 | 规则/权重/降级/决策日志 | P-OP-05 `route/RouteRulesView.vue:91-93` | ✅（降级/权重写接口无 fixture） |
| 交易 | 流水/详情 | P-OP-06 `trade/TradeOrdersView.vue` | ✅ |
| | 平台退款记录 | — | **缺失** |
| | 补单 | 仅异常池关单 | **缺失** |
| | 异常池 | `trade/TradeOrdersView.vue` abnormal | ✅ |
| | 争议 | — | **缺失** |
| | 导出中心 | P-OP-24 `govern/ExportsView.vue` | ✅（无审计） |
| 财务 | 结算/分账/分润/对账/差异/调账/发票/保证金 | P-OP-07/33/13/30/32/31/34 | ✅（分润发放接口无 fixture） |
| 风控 | 规则/名单/巡检/保全 | P-OP-08 `risk/RiskRulesView.vue` | ✅ |
| 开放 | 应用/密钥/回调/配额 | P-OP-09 `open/OpenAppsView.vue` | 部分（无密钥/配额页） |
| 商业化 | 租户生命周期 | P-OP-14 `saas/TenantsView.vue` | **假**（仅注销） |
| | 套餐 | P-OP-10 `saas/PlansView.vue` | 假（POST 无 fixture） |
| | 用量与账单 | P-OP-15 `saas/BillsView.vue` | 假（fixture 恒空、无用量） |
| | 账龄 | — | **缺失** |
| | 停机 | — | **缺失** |
| | 续约 | P-OP-16 `saas/RenewalsView.vue` | 假（只读，详情无 fixture） |
| 治理 | 审批 | `govern/ApprovalsPanel.vue` | 假（无执行步） |
| | 代操作 | — | **缺失** |
| | 配置 | `govern/GovernConfigPanel.vue` | 假（只读） |
| | 任务定义 | P-OP-28 `govern/JobDefinitionsView.vue` | ✅ |
| | 执行看板 | `govern/GovernJobPanel.vue` | 假（3 接口无 fixture） |
| | 告警 | `govern/GovernAlertPanel.vue` | 假（fixture 缺） |
| | 工单 | 同上 | ✅（列表） |
| | 日志中心 | P-OP-27 `govern/LogsCenterView.vue` | ✅（链校验路径错） |

### 服务商端（sp）

| 需求页 | 代码页 | 状态 |
|---|---|---|
| 首页（商户健康度） | P-SP-01 `PartnerHomeView.vue` | ✅ |
| 代客进件 | P-SP-02 `PartnerMerchantsView.vue:111` + `MerchantActionForm.vue` | ✅（七步不完整） |
| 商户清单 | P-SP-02 同页 | ✅ |
| 商户停用申请 | P-SP-11 `PartnerDeactivateView.vue` | ✅ |
| 商户资质台账与到期预警 | P-SP-12 `PartnerQualificationsView.vue` | ✅（只读） |
| 号源使用 | P-SP-03 `PartnerSourcesView.vue` | ✅ |
| 号源分配视图（自家） | P-SP-13 `PartnerAllocationView.vue` | ✅ |
| 分润账单 | P-SP-06 `PartnerProfitsView.vue` | ✅（只读） |
| 分润规则与商户费率 | P-SP-14 `PartnerRateView.vue` + `rate/PartnerRateForm.vue` | ✅ |
| 结算与对账差异 | P-SP-07 `PartnerSettlementsView.vue` | ✅ |
| 下级代理与推广员 | P-SP-05 `PartnerAgentsView.vue` | ✅ |
| 子账号与角色 | P-SP-15 `PartnerStaffView.vue` | **假**（0 写操作） |
| 渠道授权状态与待重授权提醒 | P-SP-16 `PartnerChannelAuthView.vue` | ✅ |
| 白标配置（P2，未开通不显示） | 无入口 | ✅ 符合"不显示" |

### 商户端（mch）

| 需求页 | 代码页 | 状态 |
|---|---|---|
| 首页（今日收款） | P-MC-01 `MchHomeView.vue` | ✅ |
| 交易流水与详情 | P-MC-02 `trade/TradesView.vue` | ✅ |
| 退款 | P-MC-03 `trade/RefundsView.vue` | ✅ |
| 对账与账单 | P-MC-05 `MchReconView.vue` / P-MC-04 `finance/SettlementsView.vue` / P-MC-06 `MchInvoicesView.vue` | ✅ |
| 门店与设备 | P-MC-07/08 `MchStoresView.vue`、`MchTerminalsView.vue` | ✅ |
| 收款码 | P-MC-13 `MchQrCodesView.vue` | 部分（只读） |
| 应用与密钥 | P-MC-09 `MchAppsView.vue` | ✅ |
| 员工与角色 | P-MC-10 `MchStaffView.vue` | ✅ |
| 费率与资料 | 资料 P-MC-12 ✅；**费率无页**（仅变更单里填版本号） | 部分 |
| 自有资质台账与到期提醒 | P-MC-14 `MchQualificationsView.vue` | ✅（只读） |
| 风险处置查看 | P-MC-15 `MchRiskView.vue` | ✅ |

### 直连商户端（dm）

| 需求页 | 代码页 | 状态 |
|---|---|---|
| 首页 | P-DM-01 `DmHomeView.vue` | ✅ |
| 渠道签约关系 | P-DM-06 `DmChannelSignView.vue` | ✅ |
| 门店与独立结算配置 | P-DM-07 `DmSettleConfigView.vue` | ✅ |
| 合单能力开关 | P-DM-08 `DmCombineView.vue` | ✅ |
| 应用与密钥 | P-DM-04 `DmAppsView.vue` | ✅ |
| 交易流水与对账 | P-DM-02 `DmTradesView.vue` / P-DM-09 `DmReconView.vue` | ✅ |

### 收银台（P-CS-01..05）

注册表已登记 5 页（`packages/access/src/page-registry.ts` P-CS-01..05），但组件在 `.archive/cashier/`，未接线 → **完全缺失**（用户指示本期不做，符合 §18.1 声明"基础支付组件 P0"未完成）。

---

## 三、P0 / P1 / P2 分档

### P0（影响收钱、对账、合规处置）

1. **服务商清退完全缺失**（§5.4）——`CLEARED` 只是筛选值，无入口、无闸门、无清算表。
2. **审批"通过≠执行"两步断开**（§15.1）——`executeApproval` 全仓 0 调用，审批通过即被视为已生效。
3. **租户 L0–L4 分级停机 0 实现**（§14.0/§14.2）——`tenants/degrade` fixture 在、前端无 api；账龄视图全无。
4. **商户注销四步 + 六道闸门缺失**（§6.10）——间连商户无注销入口。
5. **日志哈希链校验必 404**（§15.6.4）——`/logs/verify-chain` vs fixture `/logs/chain-verify` 路径不一致。
6. **告警列表必 404**（§15.5）——`/v1/admin/govern/alerts` 无 fixture。
7. **套餐保存必 404**（§14.1）——`POST /govern/plans` 无 fixture。
8. **账单确认支付 / 租户注销 / 续约详情 必 404**（§14.4/§14.5）——`bill/paid`、`tenants/close`、`renewals/detail` 无 fixture。
9. **分润发放（打款/抵扣）必 404**（§5.3）——`settle/profit/bill|confirm` 无 fixture。
10. **风险处置提交必 404**（§6.9）——`risk/disposition` 无 fixture。
11. **任务手动触发/重跑执行必 404**（§15.4.3）——`job/start|rerun|finish` 无 fixture。
12. **服务商停用六步语义与需求不符**（§5.5.1）——缺"未收敛兜底申报""报备去留""只读白名单"三步。
13. **结算账户验真五项完全缺失**（§5.2.1）——资金出口无验真。
14. **防重四要素完全缺失**（§6.5）——同一渠道可跨服务商重复报备。
15. **收银台 5 页未接线**（§18.1 P0 基础支付组件）。

### P1（人效与体验）

1. 服务商列表缺 5 列 + 6 类筛选（§5.6.2）。
2. 商户列表缺 4 列 + 多筛选 + 四套视图裁剪（§6.11.2）。
3. 直连列表缺 4 列 + 4 类筛选（§7.1.2）。
4. 子账号/角色/数据域 0 写操作（§5.6.3，op 与 sp 两端）。
5. 进件七步状态机不符、无停留态（§6.3）。
6. 自助进件六项能力全缺（§6.4）。
7. 变更四类只有枚举、无分类表单（§6.6）。
8. 收款码只读、无批量生成/停用（§6.8）。
9. 资质无上传入口、无版本历史（§6.12.4）。
10. 配置中心只读、无一键回滚（§15.3）。
11. 代操作与只看模式完全缺失（§15.2）。
12. 账龄/催收/用量明细全缺（§14.2/§14.4）。
13. op 端缺：合同、资料版本、应用密钥、门店终端、平台退款记录、争议（§18.1）。
14. 导出审计缺失（§15.6.1）。
15. 停用能力位少 2 项（4/6，§5.4）。

### P2

1. 营销增值（优惠券/积分/储值，§14.6）——完全缺失，需后置。
2. 白标配置——按"未开通不显示"，符合。
3. 收银台增强项——本期不做。

---

## 四、"假实现"细节单列（页面能点、数据不动）

| # | 页面 | 假在哪 | 触发后实际结果 |
|---|---|---|---|
| 1 | `govern/ApprovalsPanel.vue:60-77` | 只有 `decideApproval`，无执行 | 审批变 `APPROVED` 后目标对象永不回写；`executeApproval` 全仓 0 调用 |
| 2 | `govern/AccountsPanel.vue` / `RolesPanel.vue` | 只 GET | `createAccount/updateAccount/disableAccount/resetAccountPassword/handoverAccount/createRole/updateRole/deleteRole` 8 个函数 0 调用 |
| 3 | `sp/views/PartnerStaffView.vue` | 无新增/停用按钮 | 子账号无法创建 |
| 4 | `saas/TenantsView.vue:115-126` | `closeTenant` 必 404 | 点"注销"提示 MOCK_NOT_FOUND |
| 5 | `saas/PlansView.vue:104` | `savePlan` 必 404 | 新建/编辑套餐提示 MOCK_NOT_FOUND |
| 6 | `saas/BillsView.vue:116` | `markBillPaid` 必 404；列表恒空 | 永远"暂无账单" |
| 7 | `finance/ProfitsView.vue:132-266` | `billProfit/confirmProfit` 必 404 | 出账/确认分润提示 MOCK_NOT_FOUND |
| 8 | `risk/RiskDispositionPanel.vue:160-179` | `createRiskDisposition` 必 404 | 提交处置失败 |
| 9 | `govern/GovernAlertPanel.vue:23` | `fetchAlerts` 必 404 | 告警页整块报错，工单页正常 |
| 10 | `govern/GovernJobPanel.vue:30,101` | `startJob/rerunJob/finishJob` 必 404 | 手动触发/重跑/回填结果全失败 |
| 11 | `govern/LogsCenterView.vue:118` | `verify-chain` 路径错 | 哈希链校验永远报"校验失败/404" |
| 12 | `merchant/ApplymentsPanel.vue:36-44` | 6 个自定义状态任选跳转 | 可把 `SUBMITTED` 直接推到 `ACTIVATED`，绕过①–⑦ |
| 13 | `merchant/ServiceProvidersView.vue:114` | 只有启停，`CLEARED` 无动作 | 清退不可执行 |
| 14 | `mch/views/MchQrCodesView.vue` | 只读 | 无法生成/停用收款码 |
| 15 | `merchant/deactivate/*` | 六步语义错位 | "报备去留""兜底申报"永远无法登记 |
| 16 | `govern/GovernConfigPanel.vue` | 只读 | 配置无法修改，回滚无 |
| 17 | `dm/DmEditPanel.vue` | 仅通用字段可写 | 主体/结算/签约/费率四类只给文案 |

---

## 五、结论

- 服务商"开通"方向（A 商务 / B 自助）与直连"建档五步"是当前最完整的两条链；`owner_sp_no=0` 哨兵、`precheckMchCreate`、`checkAgentChain`、`evaluateCategoryGates` 等纯函数校验是真的。
- 最严重的方向性缺失集中在**退出侧**（清退/注销/报备/清算）与**治理侧**（审批执行、代操作、配置回滚）：这三块是 §5、§6、§15 的核心，而前端基本是"只读 + 文案"。
- 15 处 fixture 缺口的共性是"读接口有、写接口没有"——页面能渲染，动作必 404。建议优先补 fixture 而不是补 UI，否则所有动作类验收都是假绿。
