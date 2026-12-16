# SaaS 多租户支付中台校验主清单

- 生成日期：2026-12-16
- 权威需求基准：`D:\Projects\pos-milipay\开发文档-分层版\产品业务功能需求.md`（3621 行，已全文通读 3 轮：全文顺序精读、按章节主题回扫、清单逐条回原文核对）
- 审计范围：`pay-modules`（12 个业务模块）、`pay-shared`（含 `pay-isolation`）、`pay-boot`、`db/flyway`、`pay-web/apps/{op,sp,mch,dm}`、`pay-web/packages/{access,request,shared,ui}`
- 方式：只读静态审计（未启动服务、未连接数据库/Redis/外部渠道、未执行构建与单测）；运行期结论标注“未验证/推断”
- 判定口径：符合 / 部分符合 / 不符合 / 未验证
- 交叉证据：仓库内既有静态审计记录 `docs/audit/产品业务功能需求-前后端校验报告-20261216.md` 仅作线索，本清单关键项均回到源码重新核验

## 维度 1：租户身份与上下文

| 编号 | 检查项 | 判定标准 | 结论 | 关键证据 |
|---|---|---|---|---|
| SaaS-1.1 | tenant_id 服务端来源 | tenant_id 只能由服务端会话令牌解析，禁止请求参数/DTO 覆盖 | 部分符合 | 多数 Controller 从 `TokenClaims` 取 tenantId/spNo（如 `PartnerMerchantController.java:56-66`、`MerchantTradeController.java:58-64`）；但登录 `entry` 由客户端指定，`AuthController.java:118,272-293` 直接按 `entry` 签发 Cookie，未校验 `ownerType ↔ entry` 匹配 |
| SaaS-1.2 | 上下文注入时机 | 令牌/会话校验前必须建立可用的租户上下文，或在 guard 中显式豁免身份查询 | **不符合** | `AuthGuardFilter.java:210-244` 先调用 `tokenService.validate()`，之后才 `TenantContext.set(...)`；`HmacTokenServiceImpl.java:126-133` 的版本/租约查询触发 `IdentityMapper.xml:98-100,77-80`（`findTokenVersion`/`findLease` 缺 `tenant_id` 或上下文为空）；`MybatisSessionConfig.java:37-65` 默认 `pay.isolation.enforce=true` → `TenantSqlGuard.check` 对空主体抛 `70300004` |
| SaaS-1.3 | 上下文清理与线程复用 | `ThreadLocal` 必须在 finally 中清理；异步/定时任务不得继承请求上下文 | 符合 | `AuthGuardFilter.java:301-305`、`TenantContextFilter.java:52-57`、`OpenApiSignatureFilter.java:182-186` 均 finally 清理；定时任务显式 `TenantPrincipal.platform(...)`（`NotifyScheduler.java:28`、`JobExecutionServiceImpl.java:97` 等） |
| SaaS-1.4 | 无上下文默认拒绝 | 取不到租户主体时拒绝，不得以系统身份兜底 | 符合（设计层） | `TenantContext.require()` 抛 `IllegalStateException`（`TenantContext.java:28-35`）；`TenantContextFilter.java:47-50` 对普通路径不注入平台主体 |
| SaaS-1.5 | 平台代办 / 只看模式 | 只读、留痕、按目标租户裁剪、24h 过期、不得用于资金写 | **不符合** | `AuthGuardFilter.java:257-270` 仅对非 GET 拒绝并记录审计，GET 请求的业务 TenantContext 仍是 PLATFORM 原主体；`ViewAsState` 为进程内 Map 无 TTL（`ViewAsState.java`）；`ViewX-As` 头仅日志不切换数据域；`ViewAsLogRepository` 无写入调用方；`AuthGuardFilter.java:274-290` `X-View-As` 仅校验 GET 并写日志，未验证审批单 |
| SaaS-1.6 | 租户生命周期 | TRIAL/ACTIVE/ARREARS/FROZEN/CLOSED/REJECTED 六态完整；租户隔离与状态门禁生效 | 部分/不符合 | 存在租户生命周期服务，但状态机缺 `REJECTED`（`TenantLifecycleStateMachine.java:11-21`）；TRIAL 未禁止生产交易/未强制沙箱；L2–L4 未接入交易链路（`TenantLifecycleServiceImpl.java:139-202`）；`GovernAdminController` 存在物理删除租户入口 |

## 维度 2：租户级数据隔离

| 编号 | 检查项 | 判定标准 | 结论 | 关键证据 |
|---|---|---|---|---|
| SaaS-2.1 | 表分类登记完整 | DB 每张表都在 `TableRegistry` 登记，且分类正确、启动精确校验 | **不符合** | Flyway 共 182 张表，`TableRegistry.java:17-105` 登记 174 张，漏 `agent_profit_rule`、`alert_silence`、`daily_balance_check`、`dm_channel_config`、`password_reset_token`、`role_version`、`saas_bill_adjust`、`saved_view`；`MybatisSessionConfig.java:40-53` 只做 `registered < 159` 数量校验，无法发现漏表 |
| SaaS-2.2 | 守卫覆盖全部 SQL | MyBatis 注解/XML/原生 SQL/批量更新删除全部经过租户谓词校验 | 部分/不符合 | 仅装配 MyBatis `TenantLineGuardInterceptor`（`MybatisSessionConfig.java:65,94`）；`AdminWorkbenchService.java:38-53` 使用 `JdbcTemplate` 直连查询 `pay_order/settle_order/recon_diff` 等，完全绕过闸四 |
| SaaS-2.3 | 谓词与当前主体绑定 | SQL 中的 tenant_id/sp_no 必须绑定当前 principal，禁止字面恒真/他租户 | **不符合（高风险）** | `TenantSqlGuard.java:28-37,164-206` 仅正则检查 SQL 文本是否出现 `tenant_id =/in`、`sp_no =/in`、`sp_no='0'`，不解析绑定参数与表别名，`tenant_id = tenant_id` 或任意子查询携带谓词均可通过；`SERVICE_PROVIDER` 仅检查存在 `sp_no`，不校验值等于当前令牌 spNo |
| SaaS-2.4 | 平台角色豁免边界 | 平台跨租户访问是显式白名单、受限角色、可审计 | 部分符合 | 有 `PlatformRole.SYSTEM/AUTH_PRELOGIN/CALLBACK` 区分（`PlatformRole.java`）；但登录后平台账号均为 `SYSTEM`（`AuthGuardFilter.java:243-244` 使用 5 参构造默认 SYSTEM），平台任意接口均可跳过租户谓词 |
| SaaS-2.5 | 租户写共享表限制 | 租户只能读 B/F 类表，不能写平台表 | 符合 | `TenantSqlGuard.java:136-145`：非平台写 SHARED_READONLY/GLOBAL_FACT 直接拒绝；平台运维表非 PLATFORM 拒绝（`:113-120`） |
| SaaS-2.6 | 跨租户越权返回同形 | 传他租户 ID 返回 403/404 同形，不泄露存在性 | 部分符合 | `GlobalExceptionHandler.java:72-78` 将 `IsolationViolationException` 统一 404；`MerchantTradeController.java:91-95` 非当前商户订单 404；但多数 Controller 未做资源归属二次校验，依赖 SQL 谓词文本守卫 |
| SaaS-2.7 | 缓存/异步/导出/存储租户归属 | 缓存 key 含 tenant_id+source_no+version；导出/任务显式租户主体；文件路径带租户 | 部分/不符合 | `ExportTaskServiceImpl.java:100` 显式 `TenantContext.set(context)`；但 `export_task/export_audit/op_log/login_log` 等表归为 `PLATFORM_OPS`（`TableRegistry.java:74-96`），租户写入/查询被 `TenantSqlGuard` 拒绝（`TenantSqlGuard.java:113-120`）；`Audit` 异常存在吞掉路径；对象存储与缓存 key 未逐项审计（未见完整实现） |
| SaaS-2.8 | 轨迹表只增不改 | 轨迹/日志/流水表禁止 UPDATE/DELETE | 符合 | `TenantSqlGuard.java:42-46,147-150` 对 APPEND_ONLY 表拦截 UPDATE/DELETE；`sys_menu` 等业务表可按正常修改 |

## 维度 3：三类主体数据隔离（平台 / 服务商 / 特约商户 / 直连商户）

| 编号 | 检查项 | 判定标准 | 结论 | 关键证据 |
|---|---|---|---|---|
| SaaS-3.1 | 主体模型与数据域 | 四类账号一号一主体，数据域四值唯一，不跨主体 | 部分符合 | `DataScope` 四值存在（`DataScope.java`）；`AuthController.java:278-283` 仅按 `ownerType` 推数据域，未校验账号主体与登录入口匹配；服务商员工创建在 `IdentityMapper.xml:171-176` 被硬编码 `owner_type='MCH'` |
| SaaS-3.2 | 服务商仅见名下 | 服务商接口只查询本服务商及名下商户，跨服务商 403/404 同形 | 部分符合 | `PartnerMerchantController.java:54-97,105-155` 全部以 `claims.tenantId()/spNo()` 传参；但 `TenantSqlGuard` 仅文本检查 `sp_no`，且平台范围可绕过；`PartnerChannelAuthController.java:35-44` 以 `spNo` 拉取映射台账，却返回含 `appAuthToken` 的 `MappingSnapshot` |
| SaaS-3.3 | 商户仅见自身 | 商户端仅按令牌 tenantId + 当前 mchNo 查询，不接收客户端 mch_no | 符合（抽查） | `MerchantTradeController.java:57-66,88-96` 从令牌取 tenantId 并用 `currentMerchant(tenantId)` 强制 mchNo；`MerchantRefundController.java:58-105` 全部 `claims.tenantId()` |
| SaaS-3.4 | 直连独立数据域 | 直连归属 `sp_no='0'` 禁空，服务商视图完全不可见，链路与间连隔离 | 部分/不符合 | `TenantSqlGuard.java:176-186` 要求 DIRECT_MERCHANT 查询钉 `sp_no='0'`；但 `direct_profile` 表在 Flyway 中无 `sp_no` 列（`db/flyway/tenant/V20261204100300__v3_merchant.sql` 建表段，见既有审计 P0-01 证据），真实查询将无法满足守卫；直连与间连业务入口已分 Controller（`Dm*`），但字段投影与开户/应用密钥隔离存在缺陷（`DmAppController.java:59-86` 创建响应返回明文 `app_secret`） |
| SaaS-3.5 | 横向越权（换 ID） | 按业务单号查询/修改/删除必须带当前主体归属校验 | 部分符合 | 商户侧退款/交易查询带 tenantId（`MerchantRefundController.java:76-84`）；但调账复核/执行接口按 adjustNo 操作且复核人来自请求体（`ReconAdminController.java:46-84`）；划付/提现第二复核人来自请求体（`SettleAdminController.java`、`WithdrawAdminController.java`） |
| SaaS-3.6 | 纵向越权（换角色/入口） | 租户账号不能获取平台入口令牌；平台入口接口全部断言 PLATFORM | **不符合** | `AuthController.java:70-119,272-293` 登录入参 `entry` 客户端可控，未与 `ownerType` 强绑定；`AuthGuardFilter.java:54-58` 仅校验 Cookie 名与令牌内 `entry` 一致，令牌本身即按请求 entry 签发；`/v1/admin/**` 中仍有控制器未统一 `requirePlatform()`（见 `ChannelAdminController` 等虽多条有，但 `AuthController`/部分治理接口缺口需逐条补齐） |
| SaaS-3.7 | 字段级可见性 | 渠道成本/平台净利/密钥对租户物理不存在；渠道/号源字段对商户隐藏 | **不符合** | `TradeOrderVo.java:16-17,48-49` 含渠道/号源字段并用于商户/直连 VO（`MerchantTradeController.java:78`、`DmTradeController.java:46`）；`ChannelMerchantMappingApi.MappingSnapshot` 含明文字段 `appAuthToken` 且直接作为 `/v1/partner/channel-auth` 响应（`PartnerChannelAuthController.java:35-44`）；`DmAppController.java:84` 返回 `app_secret` |

## 维度 4：接口级与功能级权限

| 编号 | 检查项 | 判定标准 | 结论 | 关键证据 |
|---|---|---|---|---|
| SaaS-4.1 | 权限注解全覆盖 | 每个受保护接口声明 `@RequirePermission`，缺失即启动失败/运行时 403 | 部分符合 | `PermissionStartupValidator.java:30-96` 扫描 `/v1/admin`、`/v1/partner`、`/v1/mch`、`/v1/dm`，缺注解启动失败；`PermissionInterceptor.java:42-80` fail-closed 且写安全事件；但 `AuthMenuController`（`/v1/auth/menus`）与 `/v1/account/**` 未进权限体系，`NotificationController` 的 `/v1/account/notifications` 无权限码（既有审计 S-15） |
| SaaS-4.2 | 权限码注册一致性 | 前端按钮/菜单权限码与后端 `PermissionCodes` 及接口注解一致 | **不符合** | 静态扫描前端非测试源码得到 53 个前后端不一致/未注册权限字符串，包括 `dm.mch.*`、`finance.deposit.*`、`mch.qr.read`、`mch.qualification.read`、`sp.merchant.deactivate`、`sp.source.alloc`、`sp.rate.read/write`、`export.task.create`、`gov.dict/region.*`、`open.whitelabel.*` 等；例如 `DirectMerchantsView.vue:37-40` 用 `dm.mch.create/update`，后端注册为 `merchant.direct.*`（`PermissionCodes.java`） |
| SaaS-4.3 | 菜单权限按租户/角色裁剪 | `/v1/auth/menus` 按登录用户权限/数据域返回，四端一致消费 | **不符合** | `AuthMenuController.java:24-36` 挂载 `/v1/auth/menus`，但 `AuthGuardFilter.java:120-125` 的 `guarded` 路径不含 `/v1/auth/menus`、`/v1/auth/devices`（仅 `/v1/auth/logout|refresh|password` 与 account/admin 等），claims 恒空导致 403/401（既有审计 S-07）；`apps/sp|mch|dm/src/App.vue:19` 使用静态菜单只按权限过滤，只有 op 端拉取服务端菜单且失败回退静态 |
| SaaS-4.4 | 数据域只收窄不放宽 | 子账号数据域必须是管理员子集，入参 `scope/tenantId/spId` 被忽略 | **不符合** | `DataScopePolicy` 只定义策略；`data_scope/data_scope_rule` 表仅存储，查询链路未见消费；`AuthController.java:278-292` 按 `ownerType` 赋值，未按授予者收窄；`OrgServiceImpl.java` 允许请求指定 `ownerType`（既有审计 S-06） |
| SaaS-4.5 | 互斥约束 | 提交/复核、成本/路由、密钥/其他三类不得同账号同时持有 | 部分/不符合 | `PermissionExclusivity.java` 存在，但互斥集合未覆盖 `mch.refund.*`、`finance.adjust.*`、`CHANNEL_SECRET_*`、`ROUTE_GRAY_*`（既有审计 S-10）；商户退款 `approve` 未校验申请人 ≠ 审批人（`MerchantRefundController.java:79-84`）；双人复核接口接受请求体字符串 |
| SaaS-4.6 | 敏感操作双人/二次确认 | 资金/调账/划付/提现/任务重跑双人确认来自真实会话与不可复用台账 | **不符合** | 调账 `ReconAdminController.java:50-84` 复核人取 `AdjustReviewRequest.reviewer1/reviewer2`；划付/提现第二复核人取请求体字符串（既有审计 P0-06）；资金类任务确认/审批人/opNo 为请求字符串（`JobDefinitionServiceImpl.java` 等） |
| SaaS-4.7 | 开放平台接口鉴权 | 开放 API 强制验签、IP 白名单为空拒绝、防重放、限流 | 部分/不符合 | `OpenApiSignatureFilter.java:60-63` 仅 `pay.access.enabled=true` 装配，默认 `application.yml` 未配置该开关；`TradeController.java:21-33` 在请求属性缺失时回退取请求体 `request.appId()`；`HelperController.java` 用 `acceptsProfiles("prod")` 判断生产，但主配置未激活 prod profile 时沙箱接口在生产可调用 |
| SaaS-4.8 | 越权审计 | 403/隔离违规记录审计且不泄露资源存在性 | 部分符合 | `PermissionInterceptor.java:66-74` 写 `PERMISSION_DENIED` 安全事件；`GlobalExceptionHandler.java:72-78` 隔离违规统一 404；但 `IsolationViolationException` 日志打印具体消息，且事件写入失败静默降级 |

## 维度 5：支付业务合规与资金安全

| 编号 | 检查项 | 判定标准 | 结论 | 关键证据 |
|---|---|---|---|---|
| SaaS-5.1 | G1 资金不进平台账户 | 无平台钱包/可提现余额/代收代付；第二层不代扣 | 符合（代码面） | 未见平台钱包/余额对象；`ProfitServiceImpl`/`SettleService` 为记账与指令；未发现平台账户代收代码 |
| SaaS-5.2 | G2 未知不判成功/失败 | 未知只查单收敛；异常池挂起 24h 仅自动“已忽略”；不得自动冲正 | **不符合** | `AbnormalPoolServiceImpl.java:53-97` 用 `.ne("resolution","REFUND_PENDING")`，`resolution` 为 NULL 时 SQL 不匹配，OPEN 异常单永不自动忽略；`db/ddl/platform.sql:1164`；`TradeOrderServiceImpl.java` 查单 5 分钟 cutoff 使前 5 分钟悬单不扫描（既有审计 T-02/T-06） |
| SaaS-5.3 | G3 价税与分润恒等式 | 含税=不含税+税额；分润合计≤服务商应得；未处置差异禁出结算单；尾差恒等 | 部分/不符合 | 存在 `PriceTaxServiceImpl`、`FeeCalculator`；但价税巡检未完整接入结算前置；尾差 `TailDiffServiceImpl.java:46-93` 无恒等式与归集逻辑；分润上限校验/代理层级存在缺口（既有审计 R-10/R-23） |
| SaaS-5.4 | 幂等 | 下单幂等键=商户订单号+商户，唯一键最终防线，并发不双落单；回调/退款/划付幂等 | **不符合** | `TradeOrderServiceImpl.java:193-243,1155-1231` 首次并发下单查不到幂等记录即各自插 `pay_order`（唯一键含 `created_at`，`db/ddl/platform.sql:1009-1012`），幂等记录唯一键冲突被吞后继续，可能双单双扣；回调 `TradeCallbackServiceImpl.java:125-143` 验签失败也写同键 `callback_record`，可占位真实通知 |
| SaaS-5.5 | 退款安全 | 可退基数=原额−已退−处理中−预冻结；先回退分账再退本金；超额审批；原路退回 | **不符合** | `RefundServiceImpl.java:259-323` 系统退款跳过可退基数校验；分账回退在锁/状态校验前（`:343-356`）；未知 30 分钟规则未实现（按 3 次查询转人工）；手续费退还硬编码 0；`RefundServiceImpl.java:86-88` 退款查 `chargeback_case`，争议写 `recon_dispute_case`，三表不一致 |
| SaaS-5.6 | 对账与差异 | 双层对账；明细级逐笔；差异八类；五动作；只增不改；1000 元/资金动作双人；24h 自动仅忽略/登记 | **不符合** | 对账平台键用 `out_trade_no`、渠道 CSV 首列取 `pay_no`，正常单批量假差异（既有审计 T-04）；调账复核可伪造；差异处置无锁、不回写三处；文件缺失未标 NOT_ARRIVED |
| SaaS-5.7 | 结算/划付/提现/保证金/发票 | D1/T+1 以较晚者为准；划付双人无阈值+回单七要素；提现走持牌机构；保证金四栏公式；发票状态机 | 部分/不符合 | 划付旧接口 `matchReceipt(matched)` 可绕过七要素（`PayoutServiceImpl.java:389-470`）；提现无持牌打款/退票重打（`WithdrawServiceImpl.java:129-197`）；保证金 `shortfall` 用 `required-available` 且冻结无期限（`GuaranteeServiceImpl.java:70-137`）；发票可绕过审核无交付（`InvoiceServiceImpl.java:120-214`） |
| SaaS-5.8 | 回调与渠道合规 | 回调验签/解密/幂等/快速应答；渠道字段、金额单位、证书轮换差异化 | 部分/不符合 | 微信/支付宝主链路较完整；但支付宝回调 `seller_id` 缺失仅 warn（`CallbackController.java:105-121,255-271`）；支付宝撤销前未查单（`AlipayAdapter.java:499-545`）；H5 客户端 IP 在落单后才校验且回环/内网返回 null 不抛错（`TradeOrderServiceImpl.java:376-395`）；证书激活无 7 天并存/沙箱预检（`SourceCredentialServiceImpl.java:167-200`） |

## 维度 6：密钥、证书与敏感数据安全

| 编号 | 检查项 | 判定标准 | 结论 | 关键证据 |
|---|---|---|---|---|
| SaaS-6.1 | 凭证信封加密与只写不读 | 私钥/证书/令牌/APIv3 密钥 KMS 加密存储，接口只回末 4 位/到期 | **不符合** | 有 `AesGcmSecretCipher`/`EnvKekProvider`，`KmsKekProvider` 未接生产；但 `MappingSnapshot` 含明文 `appAuthToken`，`/v1/partner/channel-auth` 直接返回（`PartnerChannelAuthController.java:35-44`、`ChannelMerchantMappingApi.java:16-21`）；`ChannelAdminController.java` 参数响应返回完整 `spMchNo`；`DmAppController.java:84` 建应用返回 `app_secret` 明文 |
| SaaS-6.2 | 敏感字段脱敏与日志 | 证件号、银行卡、手机号、密钥不落日志，列表/详情/导出服务端脱敏 | 部分/不符合 | 登录日志/操作日志有脱敏框架；但 `LogWriteServiceImpl.java:116-130`、`LogQueryServiceImpl.java:310-382,540-595` 存在未统一脱敏的 beforeJson/ACCESS 详情；`IsolationViolationException` 日志输出 SQL 错误消息；导出动态列无统一白名单 |
| SaaS-6.3 | 应用密钥轮换与 IP 白名单 | 一应用一密钥只显末 4 位；轮换 7 天并存；IP 白名单为空即拒绝 | 部分符合 | `OpenApiSignatureFilter.java:107-110` IP 白名单为空或不在列表返回 403；密钥加密存储存在；轮换并存/通知链路与前端展示未完整验证 |
| SaaS-6.4 | 开放平台防重放与签名 | 时间窗 + nonce SETNX + 签名常量时间校验，依赖不可用 fail-closed | 符合（实现层） | `OpenApiSignatureFilter.java:112-165,189-203` 校验时间窗、Redis nonce（不可用返回 503）、HMAC 签名、响应签名；但受 `pay.access.enabled` 默认关闭影响整体失效 |
| SaaS-6.5 | 导出安全 | 列白名单、脱敏、水印（导出人+时间+任务号）、7 天有效、审计与幂等 | 部分/不符合 | 商户导出含 `tenant_id/channel_code` 列（`TradeOrderServiceImpl.java:808-829`、`MerchantExportController.java:48-63`）；水印缺任务号；下载次数未回写审计；导出筛选丢失（前端 query+空 body，见 `ExportButton.vue:31-33`） |

## 维度 7：前后端契约一致性

| 编号 | 检查项 | 判定标准 | 结论 | 关键证据 |
|---|---|---|---|---|
| SaaS-7.1 | 金额单位与精度 | 库内分（整数），支付宝元转换只在适配器边界，禁止浮点 | 部分符合 | `Money.java`/`FeeCalculator` 使用整数分；但 `MoneyUnitConverter` 位于 pay-kernel 且 `CallbackController.java` 业务回调直接调用（既有审计 C-13） |
| SaaS-7.2 | 请求/响应字段 | DTO 字段名、类型、分页结构、枚举与前端一致（全局 `SNAKE_CASE`） | **不符合** | 停用作业链前端 `order_no/target_step/decision/comment` 对后端 `op_no/to_stage/approved/remark`（`deactivate.ts:127-145` vs `DeactivationAdminController.java:84-97`）；凭证列表前端未传 `tenant_id` 而后端必填（`credential.ts:79-85` vs `ChannelAdminController.java:591-611`）；导出中心 DTO 用 camelCase 而后端全局 snake_case（`export-center.ts:136-149`）；直连建档/编辑 payload 与 `DirectMerchantAdminController.java:45-108` 大半不重叠 |
| SaaS-7.3 | 端点存在性 | 前端调用端点后端存在；仅 fixture 的端点不得在生产菜单呈现 | **不符合** | 静态扫描及既有审计确认仅 fixture/无后端路由包括 `/v1/admin/qrcode/**`、`/v1/admin/regions/**`、`/v1/admin/whitelabel/**`、`/v1/admin/sp/onboard/**`、`/v1/sp/onboard/**`、`/v1/admin/channel/integration`、`/v1/admin/channel/mappings`（后端为 `/channel-mapping`）、`/v1/mch/selfcheck`、`GET /v1/admin/export/tasks` |
| SaaS-7.4 | 错误码与状态枚举 | 前后端状态枚举/错误处理分支一致 | 部分/不符合 | 前端权重用 `ACTIVE`、筛选 `ENABLED/DISABLED`，后端只认 `EFFECTIVE`（`RouteWeightPanel.vue:46-52` vs `RouteAdminServiceImpl.java:111-131`）；发票前端 `NORMAL/RED` 与后端 `BLUE/RED` 不一致（`SettleInvoicePanel.vue` vs `InvoiceServiceImpl.java`） |
| SaaS-7.5 | 导出/下载链路 | 列表条件与导出一致，鉴权、脱敏、异步任务状态完整 | **不符合** | `ExportButton.vue:31-33`、`export-center.ts:157-162` 查询参数未随 body 提交；后端 provider 硬编码 `LIMIT 10000` 截断；`TradeOrdersView.vue:430-435` 未传筛选 query |

## 维度 8：审计、可观测与运维治理

| 编号 | 检查项 | 判定标准 | 结论 | 关键证据 |
|---|---|---|---|---|
| SaaS-8.1 | 审计日志完整性与不可篡改 | 操作/登录/导出/资金日志只增不改，哈希链，5 年留存 | 部分/不符合 | `TableRegistry` APPEND_ONLY 拦截改删；有 `LogHashChain`；但登录日志未接哈希链，`ACCESS` 详情脱敏缺口；应用层未限制 DELETE/UPDATE 以外路径 |
| SaaS-8.2 | 租户标识与双字段审计 | 日志带 tenant_id/主体/实际操作人；代办双字段 | 部分符合 | MDC 注入 `tenant_id/user_id`（`AuthGuardFilter.java:248-249`）；`op_log` 有 tenant_id；但 View-As 未落 `view_as_log`、未按目标租户写双字段 |
| SaaS-8.3 | 租户日志查询可达 | 租户管理员可看自家日志，跨租户仅平台审计且再记审计 | **不符合** | `TableRegistry.java:74-96` 将 `op_log/access_log/login_log` 归 `PLATFORM_OPS`，`TenantSqlGuard.java:113-120` 拒绝非 PLATFORM 访问；日志接口只有 `/v1/admin/logs/{category}`（`LogQueryController.java`） |
| SaaS-8.4 | 定时任务隔离与治理 | 任务定义 CRUD、分片发版边界、资金类双人、重跑审批、冻结期拦截 | 部分/不符合 | 存在 `JobAdminController` 14 端点与 `JobDefinitionServiceImpl`；但资金类 confirmer/approver 为请求字符串、rerun 只插 RUNNING 不执行、冻结期无拦截（既有审计 B-10） |
| SaaS-8.5 | 配置版本与回滚 | 配置四层、热更边界、只增版本、一键回滚 | 部分符合 | 有 `ConfigItemRepository/ConfigVersionRepository`；但无完整影响说明/回滚验证；需补充验收 |

## 维度 9：前端多租户与安全适配

| 编号 | 检查项 | 判定标准 | 结论 | 关键证据 |
|---|---|---|---|---|
| SaaS-9.1 | 登录态与会话 | 同源 HttpOnly Cookie、不落 localStorage、401 自动刷新一次 | 符合 | `packages/request/src/client.ts:85-315` 同源 Cookie、`X-Request-Id`、写操作 `Idempotency-Key`、401+70300005 刷新重放一次；`auth-store.ts:182-192` |
| SaaS-9.2 | 路由守卫与菜单权限 | 无权限/数据域不符落 not-found；菜单按权限与数据域裁剪 | 部分符合 | `packages/access/src/menu.ts:106-169` 按权限+数据域裁剪；`route-guard.ts:67-121` 无权限落 not-found；但写路由 `meta.write` 未配置导致只读校验失效；`sp/mch/dm` 静态菜单不消费服务端菜单 |
| SaaS-9.3 | 前端隐藏 ≠ 安全 | 所有敏感数据仅由后端裁剪，前端不依赖隐藏 | **不符合** | 后端 VO 直接返回渠道/号源/明文令牌/密钥（见 SaaS-3.7、6.1），前端隐藏无法弥补；fixture 非 PROD 默认启用可能掩盖真实契约缺陷（`apps/op/src/api/fixtures/runtime.ts:10-28`：仅 `import.meta.env.PROD` 禁用） |
| SaaS-9.4 | 权限码一致性 | 前端使用的每个权限码均在后端注册/种子中存在 | **不符合** | 见 SaaS-4.2，53 个不一致权限字符串；如 `finance.deposit.read`（`DepositsView.vue:15`）、`mch.qr.read`（`MchQrCodesView.vue:25`）、`sp.merchant.deactivate`（`sp/app-config.ts:24`） |
| SaaS-9.5 | 敏感展示与交互 | 金额格式化统一；危险动作二次确认；脱敏依赖服务端返回值 | 部分符合 | 金额 `PayAmount`/`formatMoney`；危险动作局部二次确认；脱敏值由后端返回，但后端存在未脱敏字段（中文/密钥/令牌） |

## 维度 10：测试与验证充分性

| 编号 | 检查项 | 判定标准 | 结论 | 关键证据 |
|---|---|---|---|---|
| SaaS-10.1 | 单元测试覆盖 | 核心领域算法（金额/费率/状态机/权限）有单测 | 符合（静态存在） | `pay-shared/pay-kernel/src/test`（FeeCalculator、SplitAllocator、Rounding、ChannelStateNormalizer）、`pay-modules/*/src/test` 大量服务测试；`pay-boot/src/test` 端到端 MockMvc 测试存在 |
| SaaS-10.2 | 隔离/越权集成测试 | 真实 MySQL + enforce=true 下跨租户/跨主体/字段级/降权即时性黑盒测试 | **未验证/缺口** | 本次未运行（静态审计）；现有测试多为 mock/内存 repo；`TenantSqlGuardTest` 仅文本单测；未见真实 DB 权限链集成测试报告 |
| SaaS-10.3 | 并发与资金路径测试 | 并发下单幂等、回调重放、退款超退、对账差异、划付双人测试 | **缺口/未验证** | 代码存在幂等/并发缺陷（SaaS-5.4）；未见可证伪的真实并发测试证据；本次未运行测试 |
| SaaS-10.4 | 前端契约测试 | 关闭 fixture 的联调构建逐页验证权限/菜单/字段 | **未验证/缺口** | 单测存在（`*.test.ts` 大量），但 fixture 默认开启覆盖真实网络；既有 `fixtures-guard.test.ts` 等仅保证 fixture 内部一致性 |

## 主清单结论统计

| 结论 | 数量（约） | 代表项 |
|---|---|---|
| 不符合（含高风险） | 24 | SaaS-1.2、1.5、2.1、2.3、3.6、3.7、4.2、4.3、4.4、4.6、4.7、5.2、5.4、5.5、5.6、6.1、7.2、7.3、7.5、8.3、9.3、9.4 |
| 部分符合 | 20 | SaaS-1.1、1.6、2.2、2.4、2.6、2.7、3.1、3.2、3.4、3.5、4.1、4.5、4.8、5.3、5.7、5.8、6.2、6.3、6.5、8.1、8.4、9.2、9.5 |
| 符合 | 9 | SaaS-1.3、1.4、2.5、2.8、5.1、6.4、9.1、10.1 |
| 未验证/缺口 | 3 | SaaS-10.2、10.3、10.4 |

**总体判定：不适合直接进入生产收单灰度。** 数据面具备“表分级 + 谓词守卫 + 令牌租户上下文”的正向设计，但当前存在认证链与隔离守卫冲突、表登记漏 8 张、守卫仅文本正则、权限码前后端大面积错配、资金双人复核可伪造、令牌/密钥明文外泄、并发幂等竞态等阻断级缺陷；多租户与接口级权限尚不满足企业级支付中台基线。