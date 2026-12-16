# REQ-20261210 第一批基础单元任务表（M01/M02/F03/F07）

> 依据：`docs/audit-20261210-后端/09-后端代码修改清单-定稿.md`。
> 状态由验证结果推动；本轮完成后剩余单元仍为"待开始"。

| ID | 模块 | 任务 | 验收（输入→输出） | 依赖 | 状态 | 验证证据 | 时间 |
|---|---|---|---|---|---|---|---|
| B1-01 | pay-route/pay-channel | M01 路由三个死输入 + 就绪自检 | 健康分不淘汰；剩余额度=限额−已用；就绪端点列出缺项；T-31 告警 | — | 已完成 | `RouteSelectorTest` 13/13、`RouteEngineServiceImplTest` 8/8、`ChannelQueryServiceTest` 5/5、`SourceReadinessServiceTest` 2/2 | 2026-12-10 |
| B1-02 | pay-contracts/pay-route/pay-trade | M02 凭证按号源归属租户 | 间连商户按服务商租户取凭证；未回填拒绝 | — | 已完成 | `RouteEngineServiceImplTest`、`TradeOrderServiceTest` 23/23、`TradeOrderIdempotencyTest` 5/5 | 2026-12-10 |
| B1-03 | pay-adapters/pay-trade | F03 同步/查单先过金额校验 | 金额不一致/缺失不改状态 + 异常池；一致记实付 | — | 已完成 | `TradeOrderServiceTest` 金额三例、`AlipayAdapterAmountAndSyncVerifyTest` 5/5、`WxPayAdapterPartnerTest` 6/6 | 2026-12-10 |
| B1-04 | pay-merchant | F07 服务商不得注销/清退/代改 | CANCEL/CLEAR 拒绝；SUBJECT/SETTLE_ACCOUNT 拒绝 | — | 已完成 | `DeactivationServiceTest` 25/25、`PartnerAdminServiceTest` 19/19 | 2026-12-10 |
| B1-05 | all | 全量回归 + 架构门禁 | `mvn -B test` 全绿 | B1-01~04 | 已完成 | 2026-12-10 `.\mvnw.cmd -B test` → BUILD SUCCESS（20 模块，0 失败；pay-boot 163/163；含 M03/F16/M04/F05/F06/F09/M08/F12） | 2026-12-10 |
| B1-06 | db | V68 能力矩阵基线 | 迁移可执行、幂等 | — | 未验证 | 仅静态核对，未连库执行 | — |
| B1-07 | pay-reverse | F13 退款链路租户谓词 | 申请/查单/占用汇总均带 tenant_id | — | 已完成 | `RefundServiceTest` 22/22 | 2026-12-10 |
| B1-08 | pay-settle/pay-reverse | F02 分账回退未知不退本金 | UNKNOWN 不改状态、标记回退中、退款转人工 | — | 已完成 | `SplitServiceTest` 5/5、`SplitRiskLinkageTest` 5/5、`RefundServiceTest` | 2026-12-10 |
| B1-09 | pay-govern | F11 账单金额服务端计算 | 金额=套餐价−减免；请求体无 amount | — | 已完成 | `SaasServiceTest` 6/6 | 2026-12-10 |
| B1-10 | pay-identity/pay-boot | F12 登录锁定 + TOTP | 5 次锁 15 分钟、同形响应、retry 秒数；MFA 账号校验动态码 | — | 已完成（平台强制开关默认关） | 锁定链路 10/10、`TotpVerifierTest` 4/4、`IdentityAuthServiceTest` 12/12；pay-identity 117/117 | 2026-12-10 |
| B1-11 | pay-channel/pay-trade | M06 沙箱/生产凭证隔离 | 非生产取不到生产凭证；网关随环境 | — | 已完成 | `SourceCredentialServiceTest` 9/9 | 2026-12-10 |
| B1-12 | pay-govern/pay-recon | F01 双人复核 + 阈值 | 金额只认差异单、真双人、阈值可覆盖 | M07 | 已完成 | `ReconDualReviewAllActionsTest` 5/5、`ReconServiceTest` 17/17；全仓 BUILD SUCCESS | 2026-12-10 |
| B1-13 | pay-settle/pay-merchant | F10 三个合规闸门 | 分润不得转余额、禁入类目、撤销前资金确认 | M07 | 已完成（闸门3偏严近似） | `ProfitServiceTest` 13/13、`CategoryPolicyTest` 4/4；撤销统计待按号源收窄 | 2026-12-10 |
| B1-14 | pay-govern/deploy | M07 任务对齐 + 真双人确认 | 资金类人工执行需双人；调度三处一致 | — | 已完成 | `DualConfirmationServiceTest` 6/6、`JobExecutionServiceTest` 6/6、`JobServiceTest` 5/5；全仓 BUILD SUCCESS | 2026-12-10 |
| B2-04 | pay-adapters | M05 微信/支付宝真实退款 | 退款/退款查询按官方路径与状态映射；ABNORMAL 按未知 | — | 已完成（微信验签由 M03 补齐） | `AdapterRefundTest` 8/8、`AdapterCapabilityContractTest` 4/4；全仓 BUILD SUCCESS | 2026-12-10 |
| B2-05 | pay-adapters/contracts | M03 微信签名与字段 | 完整序列号、sp/sub_openid、调起参数、应答验签 | M05 | 已完成（迁移未连库） | `WxPayAdapterM03Test` 5/5、`AdapterRefundTest` 8/8、`SourceCredentialServiceTest` 11/11；全仓 BUILD SUCCESS（20 模块，pay-boot 163/163） | 2026-12-10 |
| B2-06 | pay-adapters/pay-crypto | F16 支付宝证书模式 | 公钥证书模式 + 全链路同步验签 | M03 | 已完成（沙箱未跑） | `AlipayAdapterCertModeTest` 5/5、`CertSnCalculatorTest` 3/3、`SourceCredentialServiceTest` 14/14；全仓 BUILD SUCCESS（20 模块） | 2026-12-10 |
| B2-07 | pay-trade/access/boot | M04 回调按号源凭证 | 回调按 sourceNo 装配、验签、平台地址、受限主体 | M02/M03/M08 | 已完成（沙箱回调未跑） | `CallbackControllerTest` 7/7、`TenantSqlGuardRoleTest` 9/9、`WxCallbackVerifierTest` 3/3；全仓 BUILD SUCCESS（20 模块，pay-boot 163/163） | 2026-12-10 |
| B2-08 | pay-contracts/pay-channel/pay-trade/pay-reverse | M08 退款/查单/关单按号源凭证 | 退款用下单号源实例；装配失败 ADAPTER_NOT_READY；查单/关单同源 | M02 | 已完成 | `RefundServiceTest` 24/24（新增 2 例）、`TradeOrderServiceTest` 23/23、`ChannelQueryServiceTest` 6/6、`ArchitectureTest`+`ArchitectureRuleProbeTest` 72/72；受影响模块 BUILD SUCCESS | 2026-12-10 |
| B2-09 | pay-identity/pay-contracts | F12 TOTP 动态口令补全（部分） | mfa 字段映射；RFC6238 校验；启用 MFA 账号必须带码；平台强制开关默认关 | — | 已完成（强制默认关） | `TotpVerifierTest` 4/4、`IdentityAuthServiceTest` 12/12、pay-identity 117/117；BUILD SUCCESS | 2026-12-10 |
| B2-10 | pay-merchant/pay-contracts/db | F09 结算账户专用流程 | 申请→户名一致性→双人复核→T+1 生效；通用更新接口不得直改；划付只认 EFFECTIVE | M07 | 已完成 | `SettleAccountServiceTest` 4/4、`MerchantQueryServiceTest` 4/4、pay-merchant 128/128、`PermissionCoverageTest` 4/4、`BootSmokeTest` 6/6；BUILD SUCCESS | 2026-12-10 |
| B2-01 | 多渠道 | M03–M08（第 2 批） | 见定稿第 6 节 | B1 | 待开始 | — | — |
| B2-02 | 多渠道 | F01/F02/F10–F16（第 1 批剩余） | 见定稿第 7 节 | B1 | 待开始 | — | — |
| B2-11 | pay-merchant/pay-channel/db | F06 费率恒等式与自助调价边界 | 保存/审批/生效均过恒等式；边界由服务端数据给出；归属校验；三列快照 | — | 已完成 | `RateAdminServiceTest` 14/14、`ChannelQueryServiceTest` 7/7、pay-merchant 134/134、`BootSmokeTest` 6/6；BUILD SUCCESS | 2026-12-10 |
| B2-12 | pay-settle/pay-recon/pay-contracts/db | F05 结算 D1 + 商户维度 | entry/settle_order 增 mch_no；派生按商户+日账期；待归属清单；对账守卫支持 8 位 | M07 | 已完成 | pay-settle 125/125、pay-recon 50/50、`PermissionCoverageTest`+`BootSmokeTest`+`MapperXmlValidationTest` 11/11；BUILD SUCCESS | 2026-12-10 |
| B2-15 | pay-contracts/pay-merchant/pay-route/pay-trade/pay-identity | F08 服务商停用级联 | 服务商非 ENABLED：下单 `SP_SUSPENDED`、路由 `SP_SUSPENDED`；停用写 `sp_profile` 状态并停用名下账号；审核端点禁止直接停用 | — | 已完成 | `TradeOrderServiceTest` 26/26、`RouteEngineServiceImplTest` 9/9、`DeactivationServiceTest` 26/26、pay-merchant 135/135、pay-route 60/60、pay-trade 59/59、`BootSmokeTest`+`PermissionCoverageTest`+`MapperXmlValidationTest` 11/11；BUILD SUCCESS | 2026-12-10 |
| B2-13 | pay-channel/pay-contracts/pay-merchant/pay-trade/db | F14 回执唯一开通依据 | 无回执不开通；场景在能力矩阵内；sub_mchid≠sp_mchid；未报备不可下单 | — | 已完成（迁移未连库） | `SourceSceneReceiptGateTest` 4/4、`SourceCredentialServiceTest` 15/15、`TradeOrderServiceTest` 25/25；全仓 BUILD SUCCESS（20 模块） | 2026-12-10 |
| B2-14 | pay-adapters/pay-trade | F15 阶段 1 支付宝代调用授权 | 服务商模式必带 app_auth_token；授权错误按未知 | — | 已完成（沙箱未跑） | `AlipayAdapterPartnerTokenTest` 2/2、`AlipayAdapterCertModeTest` 5/5；全仓 BUILD SUCCESS | 2026-12-10 |
| B2-03 | 多渠道 | P-D1/P-D3、F04、F15 阶段 2、S01–S13 | 见定稿第 8/9 节 | B1/B2 | 待开始 | F05/F06/F08/F09/F14/F15 阶段1 已完成（B2-10~15） | — |
