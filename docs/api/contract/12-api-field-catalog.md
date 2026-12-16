# API 字段目录（12-api-field-catalog）

> 生成时间：2026-12-06；生成脚本：`scripts/gen-api-field-catalog.mjs`。
> 唯一输入：`docs/openapi/openapi-v1.json`（live 契约，经 verify-openapi-snapshot 门禁）。
> 口径：本文件是 P2-14 的字段级目录，按 live 契约逐条枚举；不代表 345/388/428 原始基线——
> 该三个数字来自清单 §1.7 的聚合口径，其可枚举来源 `12-api-field-catalog.md` 此前不存在，
> 无法按原文件逐条对账。校准结论与批次见 `docs/openapi/p2-14-b6-enumerable-gap.md`。

## 1. 计数

| 维度 | 数量 | 说明 |
|---|---:|---|
| paths | 254 | OpenAPI `paths` 去重路径 |
| operations | 281 | 方法级操作（get/post） |
| schemas | 338 | `components.schemas` |
| 权限码（真实） | 261 | 排除 INTERNAL/PUBLIC；与 permission-snapshot 门禁一致 |

### 与原清单聚合数的差异

| 基线 | paths | operations | schemas |
|---|---:|---:|---:|
| 原清单 §1.7 | 345 | 388 | 428 |
| 本目录（live） | 254 | 281 | 338 |
| 差 | -91 | -107 | -90 |

> 差额无法逐条归因：原 345/388/428 的字段目录未入库，无法与 live 做逐条对账。
> 本目录只对 live 契约负责；是否接受该基线见 `docs/openapi/p2-14-b6-enumerable-gap.md` §5 与 `docs/待确认问题清单.md` Q-36。

## 2. 操作目录

| # | Method | Path | operationId | 权限码 | 租户范围 | 幂等 | 审计动作 |
|---:|---|---|---|---|---|---|---|
| 1 | GET | `/v1/account/me` | me | `INTERNAL` | PLATFORM | NATURAL | READ |
| 2 | GET | `/v1/account/notifications` | list | `INTERNAL` | PLATFORM | NATURAL | READ |
| 3 | GET | `/v1/admin/channel/capabilities` | capabilities | `channel.capability.read` | PLATFORM | NATURAL | READ |
| 4 | POST | `/v1/admin/channel/capability` | saveCapability | `channel.capability.write` | PLATFORM | NONE | CREATE |
| 5 | GET | `/v1/admin/channel/categories` | categories | `channel.category.read` | PLATFORM | NATURAL | READ |
| 6 | POST | `/v1/admin/channel/category` | saveCategory | `channel.category.write` | PLATFORM | NONE | CREATE |
| 7 | GET | `/v1/admin/channel/detail` | channel | `channel.channel.detail` | PLATFORM | NATURAL | READ |
| 8 | POST | `/v1/admin/channel/export` | exportChannels | `channel.channel.export` | PLATFORM | NONE | CREATE |
| 9 | GET | `/v1/admin/channel/list` | channels | `channel.channel.read` | PLATFORM | NATURAL | READ |
| 10 | GET | `/v1/admin/channel/maintain-window` | windows | `channel.maintenance.read` | PLATFORM | NATURAL | READ |
| 11 | POST | `/v1/admin/channel/maintain-window` | saveWindow | `channel.maintenance.write` | PLATFORM | NONE | CREATE |
| 12 | GET | `/v1/admin/channel/options` | channelOptions | `channel.channel.options` | PLATFORM | NATURAL | READ |
| 13 | POST | `/v1/admin/channel/status` | channelStatus | `channel.channel.status` | PLATFORM | NONE | STATUS |
| 14 | GET | `/v1/admin/channel/status-map` | statusMap | `channel.statusmap.read` | PLATFORM | NATURAL | READ |
| 15 | POST | `/v1/admin/channel/status-map` | saveStatusMap | `channel.config.write` | PLATFORM | NONE | CREATE |
| 16 | GET | `/v1/admin/dm` | directMerchants | `merchant.direct.read` | PLATFORM | NATURAL | READ |
| 17 | GET | `/v1/admin/dm/detail` | directMerchant | `merchant.direct.detail` | PLATFORM | NATURAL | READ |
| 18 | POST | `/v1/admin/dm/export` | exportDirectMerchants | `merchant.direct.export` | PLATFORM | NONE | CREATE |
| 19 | GET | `/v1/admin/export/{exportNo}` | task | `export.task.read` | PLATFORM | NATURAL | READ |
| 20 | GET | `/v1/admin/export/{exportNo}/download` | download_1 | `export.task.download` | PLATFORM | NATURAL | READ |
| 21 | GET | `/v1/admin/govern/accounts` | accounts | `gov.account.read` | PLATFORM | NATURAL | READ |
| 22 | GET | `/v1/admin/govern/alerts` | alerts | `gov.alert.read` | PLATFORM | NATURAL | READ |
| 23 | POST | `/v1/admin/govern/alerts/ack` | ackAlert | `gov.alert.write` | PLATFORM | NONE | CREATE |
| 24 | GET | `/v1/admin/govern/announcements` | page | `gov.announcement.page` | PLATFORM | NATURAL | READ |
| 25 | POST | `/v1/admin/govern/announcements` | save | `gov.announcement.write` | PLATFORM | NONE | CREATE |
| 26 | GET | `/v1/admin/govern/announcements/detail` | detail_5 | `gov.announcement.detail` | PLATFORM | NATURAL | READ |
| 27 | POST | `/v1/admin/govern/announcements/offline` | offline | `gov.announcement.offline` | PLATFORM | NONE | CREATE |
| 28 | POST | `/v1/admin/govern/announcements/publish` | publish_1 | `gov.announcement.publish` | PLATFORM | NONE | CREATE |
| 29 | GET | `/v1/admin/govern/approvals` | approvals | `gov.approval.read` | PLATFORM | NATURAL | READ |
| 30 | POST | `/v1/admin/govern/approvals/decide` | decideApproval | `gov.approval.write` | PLATFORM | NONE | APPROVE |
| 31 | GET | `/v1/admin/govern/configs` | configs | `gov.config.read` | PLATFORM | NATURAL | READ |
| 32 | GET | `/v1/admin/govern/entitlements` | entitlements | `saas.tenant.read` | PLATFORM | NATURAL | READ |
| 33 | GET | `/v1/admin/govern/plans` | plans | `saas.plan.read` | PLATFORM | NATURAL | READ |
| 34 | POST | `/v1/admin/govern/plans` | savePlan | `saas.plan.write` | PLATFORM | NONE | CREATE |
| 35 | GET | `/v1/admin/govern/plans/detail` | plan | `saas.plan.detail` | PLATFORM | NATURAL | READ |
| 36 | GET | `/v1/admin/govern/roles` | roles | `gov.role.read` | PLATFORM | NATURAL | READ |
| 37 | POST | `/v1/admin/govern/saas/bill` | saasBill | `saas.bill.write` | PLATFORM | NONE | CREATE |
| 38 | POST | `/v1/admin/govern/saas/bill/dispute-adjust` | saasDispute | `saas.bill.adjust` | PLATFORM | NONE | CREATE |
| 39 | POST | `/v1/admin/govern/saas/bill/paid` | saasBillPaid | `saas.bill.paid` | PLATFORM | NONE | CREATE |
| 40 | POST | `/v1/admin/govern/saas/bill/void` | saasBillVoid | `saas.bill.void` | PLATFORM | NONE | CREATE |
| 41 | GET | `/v1/admin/govern/saas/bills` | bills | `saas.bill.page` | PLATFORM | NATURAL | READ |
| 42 | GET | `/v1/admin/govern/saas/bills/detail` | bill | `saas.bill.detail` | PLATFORM | NATURAL | READ |
| 43 | POST | `/v1/admin/govern/saas/bills/export` | exportBills | `saas.bill.export` | PLATFORM | NONE | CREATE |
| 44 | GET | `/v1/admin/govern/saas/renewals` | renewals | `saas.renewal.page` | PLATFORM | NATURAL | READ |
| 45 | GET | `/v1/admin/govern/saas/renewals/detail` | renewal | `saas.renewal.detail` | PLATFORM | NATURAL | READ |
| 46 | POST | `/v1/admin/govern/saas/renewals/export` | exportRenewals | `saas.renewal.export` | PLATFORM | NONE | CREATE |
| 47 | POST | `/v1/admin/govern/saas/subscribe` | saasSubscribe | `saas.subscription.write` | PLATFORM | NONE | CREATE |
| 48 | POST | `/v1/admin/govern/saas/usage` | saasUsage | `saas.usage.write` | PLATFORM | NONE | CREATE |
| 49 | GET | `/v1/admin/govern/tenants` | tenants | `saas.tenant.page` | PLATFORM | NATURAL | READ |
| 50 | POST | `/v1/admin/govern/tenants/close` | closeTenant | `saas.tenant.close` | PLATFORM | NONE | CLOSE |
| 51 | GET | `/v1/admin/govern/tenants/detail` | tenant | `saas.tenant.detail` | PLATFORM | NATURAL | READ |
| 52 | POST | `/v1/admin/govern/tenants/export` | exportTenants | `saas.tenant.export` | PLATFORM | NONE | CREATE |
| 53 | POST | `/v1/admin/govern/tenants/status` | tenantStatus | `saas.tenant.status` | PLATFORM | NONE | CREATE |
| 54 | GET | `/v1/admin/govern/tickets` | tickets_2 | `gov.ticket.read` | PLATFORM | NATURAL | READ |
| 55 | POST | `/v1/admin/govern/tickets` | createTicket | `gov.ticket.write` | PLATFORM | NONE | CREATE |
| 56 | GET | `/v1/admin/job/definitions` | definitions | `job.definition.read` | PLATFORM | NATURAL | READ |
| 57 | POST | `/v1/admin/job/execute` | execute_1 | `job.execute` | PLATFORM | NONE | CREATE |
| 58 | POST | `/v1/admin/job/finish` | finish | `job.finish` | PLATFORM | NONE | CREATE |
| 59 | POST | `/v1/admin/job/rerun` | rerun | `job.rerun` | PLATFORM | NONE | CREATE |
| 60 | POST | `/v1/admin/job/start` | start | `job.start` | PLATFORM | NONE | CREATE |
| 61 | POST | `/v1/admin/mch/apply/advance` | advance | `merchant.apply.review` | PLATFORM | NONE | CREATE |
| 62 | GET | `/v1/admin/mch/applyments` | applyments | `merchant.applyment.read` | PLATFORM | NATURAL | READ |
| 63 | GET | `/v1/admin/mch/detail` | merchant_1 | `merchant.profile.detail` | PLATFORM | NATURAL | READ |
| 64 | POST | `/v1/admin/mch/export` | exportMerchants | `merchant.profile.export` | PLATFORM | NONE | CREATE |
| 65 | GET | `/v1/admin/mch/list` | merchants_1 | `merchant.profile.read` | PLATFORM | NATURAL | READ |
| 66 | GET | `/v1/admin/mch/page` | merchantPage | `merchant.profile.page` | PLATFORM | NATURAL | READ |
| 67 | POST | `/v1/admin/mch/review` | reviewMerchant | `merchant.profile.review` | PLATFORM | NONE | APPROVE |
| 68 | GET | `/v1/admin/merchant/entity-types` | types | `merchant.entitytype.read` | PLATFORM | NATURAL | READ |
| 69 | GET | `/v1/admin/merchant/entity/{type}` | adminList | `merchant.entity.read` | PLATFORM | NATURAL | READ |
| 70 | POST | `/v1/admin/merchant/entity/{type}` | adminSave | `merchant.profile.write` | PLATFORM | NONE | CREATE |
| 71 | POST | `/v1/admin/notify/endpoint/status` | endpointStatus | `notify.endpoint.write` | PLATFORM | NONE | CREATE |
| 72 | GET | `/v1/admin/notify/messages` | messages | `notify.message.read` | PLATFORM | NATURAL | READ |
| 73 | POST | `/v1/admin/notify/resend` | resend | `notify.message.resend` | PLATFORM | NONE | CREATE |
| 74 | GET | `/v1/admin/open/apps` | apps_2 | `open.app.read` | PLATFORM | NATURAL | READ |
| 75 | GET | `/v1/admin/open/apps/detail` | app | `open.app.detail` | PLATFORM | NATURAL | READ |
| 76 | GET | `/v1/admin/open/apps/options` | options | `open.app.options` | PLATFORM | NATURAL | READ |
| 77 | POST | `/v1/admin/open/apps/status` | status | `open.app.status` | PLATFORM | NONE | CREATE |
| 78 | POST | `/v1/admin/recon/auto-close` | autoClose | `finance.recon.autoclose` | PLATFORM | NONE | CREATE |
| 79 | GET | `/v1/admin/recon/batches` | batches_1 | `finance.recon.read` | PLATFORM | NATURAL | READ |
| 80 | POST | `/v1/admin/recon/batches` | startBatch | `finance.recon.write` | PLATFORM | NONE | CREATE |
| 81 | GET | `/v1/admin/recon/diffs` | diffs | `finance.recon.diffread` | PLATFORM | NATURAL | READ |
| 82 | GET | `/v1/admin/recon/files` | files | `finance.recon.fileread` | PLATFORM | NATURAL | READ |
| 83 | POST | `/v1/admin/recon/files/parse` | parseFile | `finance.recon.fileparse` | PLATFORM | NONE | CREATE |
| 84 | POST | `/v1/admin/recon/next-round` | nextRound | `finance.recon.nextround` | PLATFORM | NONE | CREATE |
| 85 | POST | `/v1/admin/recon/reconcile` | reconcile | `finance.recon.run` | PLATFORM | NONE | CREATE |
| 86 | GET | `/v1/admin/risk/aml` | amlReports | `risk.aml.read` | PLATFORM | NATURAL | READ |
| 87 | POST | `/v1/admin/risk/aml/report` | submitAml | `risk.aml.write` | PLATFORM | NONE | CREATE |
| 88 | POST | `/v1/admin/risk/disposition` | dispose | `risk.disposition.write` | PLATFORM | NONE | CREATE |
| 89 | GET | `/v1/admin/risk/dispositions` | dispositions | `risk.disposition.read` | PLATFORM | NATURAL | READ |
| 90 | POST | `/v1/admin/risk/evaluate` | evaluate | `risk.evaluate` | PLATFORM | NONE | CREATE |
| 91 | POST | `/v1/admin/risk/evidence` | generateEvidence | `risk.evidence.write` | PLATFORM | NONE | CREATE |
| 92 | GET | `/v1/admin/risk/evidences` | evidences | `risk.evidence.read` | PLATFORM | NATURAL | READ |
| 93 | POST | `/v1/admin/risk/hold` | registerHold | `risk.hold.write` | PLATFORM | NONE | CREATE |
| 94 | GET | `/v1/admin/risk/hold/check` | checkHold | `risk.hold.check` | PLATFORM | NATURAL | READ |
| 95 | POST | `/v1/admin/risk/hold/release` | releaseHold | `risk.hold.release` | PLATFORM | NONE | CREATE |
| 96 | GET | `/v1/admin/risk/holds` | holds | `risk.hold.read` | PLATFORM | NATURAL | READ |
| 97 | POST | `/v1/admin/risk/inspection` | inspect | `risk.inspection.write` | PLATFORM | NONE | CREATE |
| 98 | GET | `/v1/admin/risk/inspections` | inspections | `risk.inspection.read` | PLATFORM | NATURAL | READ |
| 99 | GET | `/v1/admin/risk/judicial` | judicial | `risk.judicial.read` | PLATFORM | NATURAL | READ |
| 100 | POST | `/v1/admin/risk/judicial` | registerJudicial | `risk.judicial.write` | PLATFORM | NONE | CREATE |
| 101 | POST | `/v1/admin/risk/judicial/execute` | executeJudicial | `risk.judicial.execute` | PLATFORM | NONE | CREATE |
| 102 | POST | `/v1/admin/risk/level/assess` | assessLevel | `risk.level.assess` | PLATFORM | NONE | CREATE |
| 103 | POST | `/v1/admin/risk/level/change` | changeLevel | `risk.level.write` | PLATFORM | NONE | CREATE |
| 104 | GET | `/v1/admin/risk/levels/{tenantId}/{mchNo}` | level | `risk.level.read` | PLATFORM | NATURAL | READ |
| 105 | GET | `/v1/admin/risk/levels/{tenantId}/{mchNo}/history` | levelHistory | `risk.level.history` | PLATFORM | NATURAL | READ |
| 106 | POST | `/v1/admin/risk/list` | addList | `risk.list.write` | PLATFORM | NONE | CREATE |
| 107 | POST | `/v1/admin/risk/list/remove` | removeList | `risk.list.remove` | PLATFORM | NONE | CREATE |
| 108 | GET | `/v1/admin/risk/lists` | lists | `risk.list.read` | PLATFORM | NATURAL | READ |
| 109 | POST | `/v1/admin/risk/rule` | publish | `risk.rule.update` | PLATFORM | NONE | CREATE |
| 110 | POST | `/v1/admin/risk/rule/disable` | disable | `risk.rule.disable` | PLATFORM | NONE | CREATE |
| 111 | POST | `/v1/admin/risk/rule/rollback` | rollback | `risk.rule.rollback` | PLATFORM | NONE | CREATE |
| 112 | GET | `/v1/admin/risk/rules` | rules_1 | `risk.rule.read` | PLATFORM | NATURAL | READ |
| 113 | GET | `/v1/admin/risk/rules/detail` | ruleDetail | `risk.rule.detail` | PLATFORM | NATURAL | READ |
| 114 | GET | `/v1/admin/risk/rules/options` | ruleOptions_1 | `risk.rule.options` | PLATFORM | NATURAL | READ |
| 115 | POST | `/v1/admin/route/decide` | decide | `route.decision.read` | PLATFORM | NONE | CREATE |
| 116 | POST | `/v1/admin/route/degrade` | degrade | `route.degrade.write` | PLATFORM | NONE | CREATE |
| 117 | GET | `/v1/admin/route/degrades` | degrades | `route.degrade.read` | PLATFORM | NATURAL | READ |
| 118 | POST | `/v1/admin/route/recover` | recover | `route.recover.write` | PLATFORM | NONE | CREATE |
| 119 | POST | `/v1/admin/route/rule` | saveRule | `route.rule.write` | PLATFORM | NONE | CREATE |
| 120 | GET | `/v1/admin/route/rules` | rules | `route.rule.read` | PLATFORM | NATURAL | READ |
| 121 | GET | `/v1/admin/route/rules/detail` | rule | `route.rule.detail` | PLATFORM | NATURAL | READ |
| 122 | GET | `/v1/admin/route/rules/options` | ruleOptions | `route.rule.options` | PLATFORM | NATURAL | READ |
| 123 | POST | `/v1/admin/route/rules/status` | ruleStatus | `route.rule.status` | PLATFORM | NONE | CREATE |
| 124 | POST | `/v1/admin/route/weight` | saveWeight | `route.weight.write` | PLATFORM | NONE | CREATE |
| 125 | GET | `/v1/admin/route/weights` | weights | `route.weight.read` | PLATFORM | NATURAL | READ |
| 126 | GET | `/v1/admin/settle/balances` | balances | `finance.settlement.balanceread` | PLATFORM | NATURAL | READ |
| 127 | GET | `/v1/admin/settle/flows` | flows | `finance.settlement.flowread` | PLATFORM | NATURAL | READ |
| 128 | POST | `/v1/admin/settle/invoice` | issueInvoice | `finance.invoice.write` | PLATFORM | NONE | CREATE |
| 129 | GET | `/v1/admin/settle/invoices` | invoices_2 | `finance.invoice.read` | PLATFORM | NATURAL | READ |
| 130 | POST | `/v1/admin/settle/ledger/post` | postLedger | `finance.adjust.create` | PLATFORM | NONE | CREATE |
| 131 | GET | `/v1/admin/settle/orders` | settlements_3 | `finance.settlement.read` | PLATFORM | NATURAL | READ |
| 132 | POST | `/v1/admin/settle/orders/calculate` | calculateSettlement | `finance.settlement.write` | PLATFORM | NONE | CREATE |
| 133 | POST | `/v1/admin/settle/orders/confirm` | confirmSettlement | `finance.settlement.confirm` | PLATFORM | NONE | CREATE |
| 134 | GET | `/v1/admin/settle/orders/detail` | settlementDetail | `finance.settlement.detail` | PLATFORM | NATURAL | READ |
| 135 | POST | `/v1/admin/settle/orders/export` | exportSettle | `finance.settlement.export` | PLATFORM | NONE | CREATE |
| 136 | GET | `/v1/admin/settle/payouts` | payouts | `finance.payout.read` | PLATFORM | NATURAL | READ |
| 137 | POST | `/v1/admin/settle/payouts/create` | createPayout | `finance.payout.create` | PLATFORM | NONE | CREATE |
| 138 | POST | `/v1/admin/settle/payouts/failed` | markPayoutFailed | `finance.payout.fail` | PLATFORM | NONE | CREATE |
| 139 | POST | `/v1/admin/settle/payouts/paid` | markPayoutPaid | `finance.payout.paid` | PLATFORM | NONE | CREATE |
| 140 | POST | `/v1/admin/settle/payouts/review` | reviewPayout | `finance.payout.review` | PLATFORM | NONE | APPROVE |
| 141 | POST | `/v1/admin/settle/payouts/submit` | submitPayout | `finance.payout.submit` | PLATFORM | NONE | CREATE |
| 142 | POST | `/v1/admin/settle/profit/bill` | profitBill | `finance.profit.bill` | PLATFORM | NONE | CREATE |
| 143 | POST | `/v1/admin/settle/profit/confirm` | confirmProfit | `finance.profit.write` | PLATFORM | NONE | CREATE |
| 144 | GET | `/v1/admin/settle/profits` | profits_1 | `finance.profit.read` | PLATFORM | NATURAL | READ |
| 145 | GET | `/v1/admin/settle/profits/detail` | profitDetail | `finance.profit.detail` | PLATFORM | NATURAL | READ |
| 146 | POST | `/v1/admin/settle/split` | createDistribution | `finance.split.create` | PLATFORM | NONE | CREATE |
| 147 | GET | `/v1/admin/settle/vouchers` | vouchers | `finance.settlement.voucherread` | PLATFORM | NATURAL | READ |
| 148 | POST | `/v1/admin/source/appid` | saveAppid | `channel.appid.write` | PLATFORM | NONE | CREATE |
| 149 | GET | `/v1/admin/source/appids` | appids | `channel.appid.read` | PLATFORM | NATURAL | READ |
| 150 | GET | `/v1/admin/source/capacity` | capacity | `channel.capacity.read` | PLATFORM | NATURAL | READ |
| 151 | POST | `/v1/admin/source/capacity` | saveCapacity | `channel.capacity.write` | PLATFORM | NONE | CREATE |
| 152 | POST | `/v1/admin/source/cost-version` | saveCost | `channel.cost.write` | PLATFORM | NONE | CREATE |
| 153 | GET | `/v1/admin/source/cost-versions` | costVersions | `channel.cost.read` | PLATFORM | NATURAL | READ |
| 154 | GET | `/v1/admin/source/detail` | source | `channel.source.detail` | PLATFORM | NATURAL | READ |
| 155 | POST | `/v1/admin/source/export` | exportSources | `channel.source.export` | PLATFORM | NONE | CREATE |
| 156 | GET | `/v1/admin/source/health` | health | `channel.health.read` | PLATFORM | NATURAL | READ |
| 157 | GET | `/v1/admin/source/list` | sources_1 | `channel.source.read` | PLATFORM | NATURAL | READ |
| 158 | GET | `/v1/admin/source/options` | sourceOptions | `channel.source.options` | PLATFORM | NATURAL | READ |
| 159 | GET | `/v1/admin/source/param` | param | `channel.param.read` | PLATFORM | NATURAL | READ |
| 160 | POST | `/v1/admin/source/param` | saveParam | `channel.param.write` | PLATFORM | NONE | CREATE |
| 161 | POST | `/v1/admin/source/reserve` | reserve | `channel.capacity.reserve` | PLATFORM | NONE | CREATE |
| 162 | POST | `/v1/admin/source/scene` | saveScene | `channel.scene.write` | PLATFORM | NONE | CREATE |
| 163 | GET | `/v1/admin/source/scenes` | scenes | `channel.scene.read` | PLATFORM | NATURAL | READ |
| 164 | POST | `/v1/admin/source/status` | changeStatus_1 | `channel.account.online` | PLATFORM | NONE | CREATE |
| 165 | GET | `/v1/admin/sp` | serviceProviders | `sp.profile.read` | PLATFORM | NATURAL | READ |
| 166 | GET | `/v1/admin/sp/detail` | serviceProvider | `sp.profile.detail` | PLATFORM | NATURAL | READ |
| 167 | POST | `/v1/admin/sp/export` | exportServiceProviders | `sp.profile.export` | PLATFORM | NONE | CREATE |
| 168 | POST | `/v1/admin/sp/review` | reviewServiceProvider | `sp.profile.review` | PLATFORM | NONE | APPROVE |
| 169 | POST | `/v1/admin/trade/abnormal/close` | closeAbnormal | `trade.abnormal.write` | PLATFORM | NONE | CLOSE |
| 170 | GET | `/v1/admin/trade/abnormals` | abnormals | `trade.abnormal.read` | PLATFORM | NATURAL | READ |
| 171 | GET | `/v1/admin/trade/orders` | orders | `trade.order.page` | PLATFORM | NATURAL | READ |
| 172 | POST | `/v1/admin/trade/orders/close` | closeOrder | `trade.order.close` | PLATFORM | NONE | CLOSE |
| 173 | GET | `/v1/admin/trade/orders/detail` | orderDetail | `trade.order.detail` | PLATFORM | NATURAL | READ |
| 174 | POST | `/v1/admin/trade/orders/export` | exportTrade | `trade.order.export` | PLATFORM | NONE | CREATE |
| 175 | POST | `/v1/admin/view-as` | viewAs | `gov.actas.apply` | PLATFORM | NONE | CREATE |
| 176 | POST | `/v1/auth/login` | login | `INTERNAL` | PLATFORM | SESSION | CREATE |
| 177 | POST | `/v1/auth/logout` | logout | `INTERNAL` | PLATFORM | SESSION | CREATE |
| 178 | POST | `/v1/auth/password` | changePassword | `INTERNAL` | PLATFORM | NONE | CREATE |
| 179 | POST | `/v1/auth/refresh` | refresh | `INTERNAL` | PLATFORM | SESSION | CREATE |
| 180 | POST | `/v1/auth/sms/login` | smsLogin | `INTERNAL` | PLATFORM | NONE | CREATE |
| 181 | POST | `/v1/auth/sms/send` | sendSms | `INTERNAL` | PLATFORM | NONE | CREATE |
| 182 | POST | `/v1/callback/alipay` | alipay | `PUBLIC` | PUBLIC | NONE | CREATE |
| 183 | POST | `/v1/callback/wxpay` | wxpay | `PUBLIC` | PUBLIC | NONE | CREATE |
| 184 | GET | `/v1/dm/apps` | apps_1 | `dm.app.read` | DIRECT_MERCHANT | NATURAL | READ |
| 185 | POST | `/v1/dm/apps` | create_3 | `dm.app.create` | DIRECT_MERCHANT | NONE | CREATE |
| 186 | POST | `/v1/dm/apps/rotate` | rotate | `dm.app.rotate` | DIRECT_MERCHANT | NONE | CREATE |
| 187 | GET | `/v1/dm/home` | home_2 | `dm.home.read` | DIRECT_MERCHANT | NATURAL | READ |
| 188 | GET | `/v1/dm/profile` | profile_2 | `dm.profile.read` | DIRECT_MERCHANT | NATURAL | READ |
| 189 | POST | `/v1/dm/profile` | update_1 | `dm.profile.update` | DIRECT_MERCHANT | NONE | CREATE |
| 190 | POST | `/v1/dm/profile/submit` | submit | `dm.profile.submit` | DIRECT_MERCHANT | NONE | SUBMIT |
| 191 | POST | `/v1/dm/refunds` | apply_4 | `dm.refund.apply` | DIRECT_MERCHANT | KEY | REFUND |
| 192 | GET | `/v1/dm/settlements` | settlements_2 | `dm.settlement.read` | DIRECT_MERCHANT | NATURAL | READ |
| 193 | GET | `/v1/dm/settlements/detail` | settlement_2 | `dm.settlement.detail` | DIRECT_MERCHANT | NATURAL | READ |
| 194 | GET | `/v1/dm/trades` | trades_1 | `dm.trade.read` | DIRECT_MERCHANT | NATURAL | READ |
| 195 | GET | `/v1/dm/trades/detail` | detail_4 | `dm.trade.detail` | DIRECT_MERCHANT | NATURAL | READ |
| 196 | POST | `/v1/helper/callback/test` | callbackTest | `INTERNAL` | MERCHANT | NONE | CREATE |
| 197 | POST | `/v1/helper/fee/estimate` | feeEstimate | `INTERNAL` | MERCHANT | NONE | CREATE |
| 198 | GET | `/v1/helper/ping` | ping | `PUBLIC` | PUBLIC | NATURAL | READ |
| 199 | POST | `/v1/helper/ping` | signedPing | `PUBLIC` | PUBLIC | NONE | CREATE |
| 200 | POST | `/v1/helper/sign/verify` | signVerify | `INTERNAL` | MERCHANT | NONE | CREATE |
| 201 | GET | `/v1/mch/announcements` | announcements_1 | `mch.announcement.read` | MERCHANT | NATURAL | READ |
| 202 | POST | `/v1/mch/apply` | apply_3 | `mch.apply.write` | MERCHANT | NONE | CREATE |
| 203 | GET | `/v1/mch/apply/list` | myApplyments | `mch.apply.read` | MERCHANT | NATURAL | READ |
| 204 | GET | `/v1/mch/apps` | apps | `mch.app.read` | MERCHANT | NATURAL | READ |
| 205 | POST | `/v1/mch/apps` | saveApp | `mch.app.write` | MERCHANT | NONE | CREATE |
| 206 | POST | `/v1/mch/apps/rotate` | appRotate | `mch.app.rotate` | MERCHANT | NONE | CREATE |
| 207 | POST | `/v1/mch/apps/status` | appStatus | `mch.app.status` | MERCHANT | NONE | CREATE |
| 208 | GET | `/v1/mch/entity/{type}` | mchList | `mch.entity.read` | MERCHANT | NATURAL | READ |
| 209 | POST | `/v1/mch/entity/{type}` | mchSave | `mch.entity.write` | MERCHANT | NONE | CREATE |
| 210 | GET | `/v1/mch/export/{exportNo}` | mchExportTaskGet | `mch.export.task.read` | MERCHANT | NATURAL | READ |
| 211 | GET | `/v1/mch/export/{exportNo}/download` | mchExportTaskDownload | `mch.export.task.download` | MERCHANT | NATURAL | READ |
| 212 | GET | `/v1/mch/home` | home_1 | `mch.home.read` | MERCHANT | NATURAL | READ |
| 213 | GET | `/v1/mch/invoices` | invoices_1 | `mch.invoice.read` | MERCHANT | NATURAL | READ |
| 214 | POST | `/v1/mch/invoices` | applyInvoice_1 | `mch.invoice.apply` | MERCHANT | NONE | CREATE |
| 215 | GET | `/v1/mch/invoices/detail` | invoice_1 | `mch.invoice.detail` | MERCHANT | NATURAL | READ |
| 216 | GET | `/v1/mch/profile` | profile_1 | `mch.profile.read` | MERCHANT | NATURAL | READ |
| 217 | POST | `/v1/mch/profile` | update | `mch.profile.update` | MERCHANT | NONE | CREATE |
| 218 | GET | `/v1/mch/recon/batches` | batches | `mch.recon.read` | MERCHANT | NATURAL | READ |
| 219 | GET | `/v1/mch/recon/batches/detail` | detail_3 | `mch.recon.detail` | MERCHANT | NATURAL | READ |
| 220 | GET | `/v1/mch/recon/batches/download` | download | `mch.recon.download` | MERCHANT | NATURAL | READ |
| 221 | GET | `/v1/mch/refunds` | refunds | `mch.refund.read` | MERCHANT | NATURAL | READ |
| 222 | POST | `/v1/mch/refunds` | apply_2 | `mch.refund.apply` | MERCHANT | NONE | CREATE |
| 223 | POST | `/v1/mch/refunds/approve` | approve | `mch.refund.approve` | MERCHANT | NONE | APPROVE |
| 224 | GET | `/v1/mch/refunds/detail` | detail_2 | `mch.refund.detail` | MERCHANT | NATURAL | READ |
| 225 | POST | `/v1/mch/refunds/execute` | execute | `mch.refund.execute` | MERCHANT | NONE | CREATE |
| 226 | GET | `/v1/mch/settlements` | settlements_1 | `mch.settlement.read` | MERCHANT | NATURAL | READ |
| 227 | GET | `/v1/mch/settlements/detail` | settlement_1 | `mch.settlement.detail` | MERCHANT | NATURAL | READ |
| 228 | GET | `/v1/mch/settlements/{settleNo}/download` | mchSettlementDownload | `mch.settlement.download` | MERCHANT | NATURAL | READ |
| 229 | GET | `/v1/mch/staff` | staff | `mch.staff.read` | MERCHANT | NATURAL | READ |
| 230 | POST | `/v1/mch/staff` | create_2 | `mch.staff.create` | MERCHANT | NONE | CREATE |
| 231 | POST | `/v1/mch/staff/role` | changeRole | `mch.staff.role` | MERCHANT | NONE | CREATE |
| 232 | POST | `/v1/mch/staff/status` | changeStatus | `mch.staff.status` | MERCHANT | NONE | CREATE |
| 233 | GET | `/v1/mch/stores` | stores | `mch.store.read` | MERCHANT | NATURAL | READ |
| 234 | POST | `/v1/mch/stores` | saveStore | `mch.store.write` | MERCHANT | NONE | CREATE |
| 235 | POST | `/v1/mch/stores/status` | storeStatus | `mch.store.status` | MERCHANT | NONE | CREATE |
| 236 | GET | `/v1/mch/terminals` | terminals | `mch.terminal.read` | MERCHANT | NATURAL | READ |
| 237 | POST | `/v1/mch/terminals` | saveTerminal | `mch.terminal.write` | MERCHANT | NONE | CREATE |
| 238 | POST | `/v1/mch/terminals/unbind` | terminalUnbind | `mch.terminal.unbind` | MERCHANT | NONE | CREATE |
| 239 | GET | `/v1/mch/tickets` | tickets_1 | `mch.ticket.read` | MERCHANT | NATURAL | READ |
| 240 | POST | `/v1/mch/tickets` | create_1 | `mch.ticket.create` | MERCHANT | NONE | CREATE |
| 241 | GET | `/v1/mch/tickets/detail` | ticket_1 | `mch.ticket.detail` | MERCHANT | NATURAL | READ |
| 242 | POST | `/v1/mch/tickets/reply` | reply_1 | `mch.ticket.reply` | MERCHANT | NONE | CREATE |
| 243 | GET | `/v1/mch/trades` | trades | `mch.trade.read` | MERCHANT | NATURAL | READ |
| 244 | GET | `/v1/mch/trades/detail` | detail_1 | `mch.trade.detail` | MERCHANT | NATURAL | READ |
| 245 | POST | `/v1/mch/trades/export` | mchTradeExportSubmit | `mch.trade.export` | MERCHANT | NONE | CREATE |
| 246 | GET | `/v1/partner/agents` | agents | `sp.agent.read` | SERVICE_PROVIDER | NATURAL | READ |
| 247 | POST | `/v1/partner/agents` | createAgent | `sp.agent.create` | SERVICE_PROVIDER | NONE | CREATE |
| 248 | POST | `/v1/partner/agents/status` | agentStatus | `sp.agent.status` | SERVICE_PROVIDER | NONE | CREATE |
| 249 | GET | `/v1/partner/announcements` | announcements | `sp.announcement.read` | SERVICE_PROVIDER | NATURAL | READ |
| 250 | GET | `/v1/partner/home` | home | `sp.home.read` | SERVICE_PROVIDER | NATURAL | READ |
| 251 | GET | `/v1/partner/invoices` | invoices | `sp.invoice.read` | SERVICE_PROVIDER | NATURAL | READ |
| 252 | POST | `/v1/partner/invoices` | applyInvoice | `sp.invoice.apply` | SERVICE_PROVIDER | NONE | CREATE |
| 253 | GET | `/v1/partner/invoices/detail` | invoice | `sp.invoice.detail` | SERVICE_PROVIDER | NATURAL | READ |
| 254 | GET | `/v1/partner/merchants` | merchants | `sp.merchant.read` | SERVICE_PROVIDER | NATURAL | READ |
| 255 | POST | `/v1/partner/merchants/apply` | apply_1 | `sp.merchant.apply` | SERVICE_PROVIDER | NONE | CREATE |
| 256 | POST | `/v1/partner/merchants/change` | change | `sp.merchant.change` | SERVICE_PROVIDER | NONE | CREATE |
| 257 | GET | `/v1/partner/merchants/detail` | merchant | `sp.merchant.detail` | SERVICE_PROVIDER | NATURAL | READ |
| 258 | POST | `/v1/partner/merchants/review` | review | `sp.merchant.review` | SERVICE_PROVIDER | NONE | APPROVE |
| 259 | GET | `/v1/partner/profile` | profile | `sp.profile.self.read` | SERVICE_PROVIDER | NATURAL | READ |
| 260 | POST | `/v1/partner/profile` | updateProfile | `sp.profile.update` | SERVICE_PROVIDER | NONE | CREATE |
| 261 | POST | `/v1/partner/profile/submit` | submitProfile | `sp.profile.submit` | SERVICE_PROVIDER | NONE | SUBMIT |
| 262 | GET | `/v1/partner/profits` | profits | `sp.profit.read` | SERVICE_PROVIDER | NATURAL | READ |
| 263 | GET | `/v1/partner/profits/detail` | profit | `sp.profit.detail` | SERVICE_PROVIDER | NATURAL | READ |
| 264 | GET | `/v1/partner/promoters` | promoters | `sp.promoter.read` | SERVICE_PROVIDER | NATURAL | READ |
| 265 | POST | `/v1/partner/promoters` | createPromoter | `sp.promoter.create` | SERVICE_PROVIDER | NONE | CREATE |
| 266 | GET | `/v1/partner/promoters/relations` | promoterRelations | `sp.promoter.relation.read` | SERVICE_PROVIDER | NATURAL | READ |
| 267 | POST | `/v1/partner/promoters/status` | promoterStatus | `sp.promoter.status` | SERVICE_PROVIDER | NONE | CREATE |
| 268 | POST | `/v1/partner/route-view` | view | `sp.route.view` | SERVICE_PROVIDER | NONE | CREATE |
| 269 | GET | `/v1/partner/settlements` | settlements | `sp.settlement.read` | SERVICE_PROVIDER | NATURAL | READ |
| 270 | GET | `/v1/partner/settlements/detail` | settlement | `sp.settlement.detail` | SERVICE_PROVIDER | NATURAL | READ |
| 271 | GET | `/v1/partner/sources` | sources | `sp.source.read` | SERVICE_PROVIDER | NATURAL | READ |
| 272 | GET | `/v1/partner/sources/detail` | detail | `sp.source.detail` | SERVICE_PROVIDER | NATURAL | READ |
| 273 | GET | `/v1/partner/tickets` | tickets | `sp.ticket.read` | SERVICE_PROVIDER | NATURAL | READ |
| 274 | POST | `/v1/partner/tickets` | create | `sp.ticket.create` | SERVICE_PROVIDER | NONE | CREATE |
| 275 | GET | `/v1/partner/tickets/detail` | ticket | `sp.ticket.detail` | SERVICE_PROVIDER | NATURAL | READ |
| 276 | POST | `/v1/partner/tickets/reply` | reply | `sp.ticket.reply` | SERVICE_PROVIDER | NONE | CREATE |
| 277 | POST | `/v1/pay/close` | close | `INTERNAL` | MERCHANT | REQUIRED | CLOSE |
| 278 | GET | `/v1/pay/query` | query_1 | `INTERNAL` | MERCHANT | NATURAL | READ |
| 279 | POST | `/v1/pay/unified` | unified | `INTERNAL` | MERCHANT | REQUIRED | CREATE |
| 280 | POST | `/v1/refund/apply` | apply | `INTERNAL` | MERCHANT | REQUIRED | CREATE |
| 281 | GET | `/v1/refund/query` | query | `INTERNAL` | MERCHANT | NATURAL | READ |

## 3. 权限码分布

| 权限码 | 操作数 | 操作 |
|---|---:|---|
| `channel.account.online` | 1 | `POST /v1/admin/source/status` |
| `channel.appid.read` | 1 | `GET /v1/admin/source/appids` |
| `channel.appid.write` | 1 | `POST /v1/admin/source/appid` |
| `channel.capability.read` | 1 | `GET /v1/admin/channel/capabilities` |
| `channel.capability.write` | 1 | `POST /v1/admin/channel/capability` |
| `channel.capacity.read` | 1 | `GET /v1/admin/source/capacity` |
| `channel.capacity.reserve` | 1 | `POST /v1/admin/source/reserve` |
| `channel.capacity.write` | 1 | `POST /v1/admin/source/capacity` |
| `channel.category.read` | 1 | `GET /v1/admin/channel/categories` |
| `channel.category.write` | 1 | `POST /v1/admin/channel/category` |
| `channel.channel.detail` | 1 | `GET /v1/admin/channel/detail` |
| `channel.channel.export` | 1 | `POST /v1/admin/channel/export` |
| `channel.channel.options` | 1 | `GET /v1/admin/channel/options` |
| `channel.channel.read` | 1 | `GET /v1/admin/channel/list` |
| `channel.channel.status` | 1 | `POST /v1/admin/channel/status` |
| `channel.config.write` | 1 | `POST /v1/admin/channel/status-map` |
| `channel.cost.read` | 1 | `GET /v1/admin/source/cost-versions` |
| `channel.cost.write` | 1 | `POST /v1/admin/source/cost-version` |
| `channel.health.read` | 1 | `GET /v1/admin/source/health` |
| `channel.maintenance.read` | 1 | `GET /v1/admin/channel/maintain-window` |
| `channel.maintenance.write` | 1 | `POST /v1/admin/channel/maintain-window` |
| `channel.param.read` | 1 | `GET /v1/admin/source/param` |
| `channel.param.write` | 1 | `POST /v1/admin/source/param` |
| `channel.scene.read` | 1 | `GET /v1/admin/source/scenes` |
| `channel.scene.write` | 1 | `POST /v1/admin/source/scene` |
| `channel.source.detail` | 1 | `GET /v1/admin/source/detail` |
| `channel.source.export` | 1 | `POST /v1/admin/source/export` |
| `channel.source.options` | 1 | `GET /v1/admin/source/options` |
| `channel.source.read` | 1 | `GET /v1/admin/source/list` |
| `channel.statusmap.read` | 1 | `GET /v1/admin/channel/status-map` |
| `dm.app.create` | 1 | `POST /v1/dm/apps` |
| `dm.app.read` | 1 | `GET /v1/dm/apps` |
| `dm.app.rotate` | 1 | `POST /v1/dm/apps/rotate` |
| `dm.home.read` | 1 | `GET /v1/dm/home` |
| `dm.profile.read` | 1 | `GET /v1/dm/profile` |
| `dm.profile.submit` | 1 | `POST /v1/dm/profile/submit` |
| `dm.profile.update` | 1 | `POST /v1/dm/profile` |
| `dm.refund.apply` | 1 | `POST /v1/dm/refunds` |
| `dm.settlement.detail` | 1 | `GET /v1/dm/settlements/detail` |
| `dm.settlement.read` | 1 | `GET /v1/dm/settlements` |
| `dm.trade.detail` | 1 | `GET /v1/dm/trades/detail` |
| `dm.trade.read` | 1 | `GET /v1/dm/trades` |
| `export.task.download` | 1 | `GET /v1/admin/export/{exportNo}/download` |
| `export.task.read` | 1 | `GET /v1/admin/export/{exportNo}` |
| `finance.adjust.create` | 1 | `POST /v1/admin/settle/ledger/post` |
| `finance.invoice.read` | 1 | `GET /v1/admin/settle/invoices` |
| `finance.invoice.write` | 1 | `POST /v1/admin/settle/invoice` |
| `finance.payout.create` | 1 | `POST /v1/admin/settle/payouts/create` |
| `finance.payout.fail` | 1 | `POST /v1/admin/settle/payouts/failed` |
| `finance.payout.paid` | 1 | `POST /v1/admin/settle/payouts/paid` |
| `finance.payout.read` | 1 | `GET /v1/admin/settle/payouts` |
| `finance.payout.review` | 1 | `POST /v1/admin/settle/payouts/review` |
| `finance.payout.submit` | 1 | `POST /v1/admin/settle/payouts/submit` |
| `finance.profit.bill` | 1 | `POST /v1/admin/settle/profit/bill` |
| `finance.profit.detail` | 1 | `GET /v1/admin/settle/profits/detail` |
| `finance.profit.read` | 1 | `GET /v1/admin/settle/profits` |
| `finance.profit.write` | 1 | `POST /v1/admin/settle/profit/confirm` |
| `finance.recon.autoclose` | 1 | `POST /v1/admin/recon/auto-close` |
| `finance.recon.diffread` | 1 | `GET /v1/admin/recon/diffs` |
| `finance.recon.fileparse` | 1 | `POST /v1/admin/recon/files/parse` |
| `finance.recon.fileread` | 1 | `GET /v1/admin/recon/files` |
| `finance.recon.nextround` | 1 | `POST /v1/admin/recon/next-round` |
| `finance.recon.read` | 1 | `GET /v1/admin/recon/batches` |
| `finance.recon.run` | 1 | `POST /v1/admin/recon/reconcile` |
| `finance.recon.write` | 1 | `POST /v1/admin/recon/batches` |
| `finance.settlement.balanceread` | 1 | `GET /v1/admin/settle/balances` |
| `finance.settlement.confirm` | 1 | `POST /v1/admin/settle/orders/confirm` |
| `finance.settlement.detail` | 1 | `GET /v1/admin/settle/orders/detail` |
| `finance.settlement.export` | 1 | `POST /v1/admin/settle/orders/export` |
| `finance.settlement.flowread` | 1 | `GET /v1/admin/settle/flows` |
| `finance.settlement.read` | 1 | `GET /v1/admin/settle/orders` |
| `finance.settlement.voucherread` | 1 | `GET /v1/admin/settle/vouchers` |
| `finance.settlement.write` | 1 | `POST /v1/admin/settle/orders/calculate` |
| `finance.split.create` | 1 | `POST /v1/admin/settle/split` |
| `gov.account.read` | 1 | `GET /v1/admin/govern/accounts` |
| `gov.actas.apply` | 1 | `POST /v1/admin/view-as` |
| `gov.alert.read` | 1 | `GET /v1/admin/govern/alerts` |
| `gov.alert.write` | 1 | `POST /v1/admin/govern/alerts/ack` |
| `gov.announcement.detail` | 1 | `GET /v1/admin/govern/announcements/detail` |
| `gov.announcement.offline` | 1 | `POST /v1/admin/govern/announcements/offline` |
| `gov.announcement.page` | 1 | `GET /v1/admin/govern/announcements` |
| `gov.announcement.publish` | 1 | `POST /v1/admin/govern/announcements/publish` |
| `gov.announcement.write` | 1 | `POST /v1/admin/govern/announcements` |
| `gov.approval.read` | 1 | `GET /v1/admin/govern/approvals` |
| `gov.approval.write` | 1 | `POST /v1/admin/govern/approvals/decide` |
| `gov.config.read` | 1 | `GET /v1/admin/govern/configs` |
| `gov.role.read` | 1 | `GET /v1/admin/govern/roles` |
| `gov.ticket.read` | 1 | `GET /v1/admin/govern/tickets` |
| `gov.ticket.write` | 1 | `POST /v1/admin/govern/tickets` |
| `job.definition.read` | 1 | `GET /v1/admin/job/definitions` |
| `job.execute` | 1 | `POST /v1/admin/job/execute` |
| `job.finish` | 1 | `POST /v1/admin/job/finish` |
| `job.rerun` | 1 | `POST /v1/admin/job/rerun` |
| `job.start` | 1 | `POST /v1/admin/job/start` |
| `mch.announcement.read` | 1 | `GET /v1/mch/announcements` |
| `mch.app.read` | 1 | `GET /v1/mch/apps` |
| `mch.app.rotate` | 1 | `POST /v1/mch/apps/rotate` |
| `mch.app.status` | 1 | `POST /v1/mch/apps/status` |
| `mch.app.write` | 1 | `POST /v1/mch/apps` |
| `mch.apply.read` | 1 | `GET /v1/mch/apply/list` |
| `mch.apply.write` | 1 | `POST /v1/mch/apply` |
| `mch.entity.read` | 1 | `GET /v1/mch/entity/{type}` |
| `mch.entity.write` | 1 | `POST /v1/mch/entity/{type}` |
| `mch.export.task.download` | 1 | `GET /v1/mch/export/{exportNo}/download` |
| `mch.export.task.read` | 1 | `GET /v1/mch/export/{exportNo}` |
| `mch.home.read` | 1 | `GET /v1/mch/home` |
| `mch.invoice.apply` | 1 | `POST /v1/mch/invoices` |
| `mch.invoice.detail` | 1 | `GET /v1/mch/invoices/detail` |
| `mch.invoice.read` | 1 | `GET /v1/mch/invoices` |
| `mch.profile.read` | 1 | `GET /v1/mch/profile` |
| `mch.profile.update` | 1 | `POST /v1/mch/profile` |
| `mch.recon.detail` | 1 | `GET /v1/mch/recon/batches/detail` |
| `mch.recon.download` | 1 | `GET /v1/mch/recon/batches/download` |
| `mch.recon.read` | 1 | `GET /v1/mch/recon/batches` |
| `mch.refund.apply` | 1 | `POST /v1/mch/refunds` |
| `mch.refund.approve` | 1 | `POST /v1/mch/refunds/approve` |
| `mch.refund.detail` | 1 | `GET /v1/mch/refunds/detail` |
| `mch.refund.execute` | 1 | `POST /v1/mch/refunds/execute` |
| `mch.refund.read` | 1 | `GET /v1/mch/refunds` |
| `mch.settlement.detail` | 1 | `GET /v1/mch/settlements/detail` |
| `mch.settlement.download` | 1 | `GET /v1/mch/settlements/{settleNo}/download` |
| `mch.settlement.read` | 1 | `GET /v1/mch/settlements` |
| `mch.staff.create` | 1 | `POST /v1/mch/staff` |
| `mch.staff.read` | 1 | `GET /v1/mch/staff` |
| `mch.staff.role` | 1 | `POST /v1/mch/staff/role` |
| `mch.staff.status` | 1 | `POST /v1/mch/staff/status` |
| `mch.store.read` | 1 | `GET /v1/mch/stores` |
| `mch.store.status` | 1 | `POST /v1/mch/stores/status` |
| `mch.store.write` | 1 | `POST /v1/mch/stores` |
| `mch.terminal.read` | 1 | `GET /v1/mch/terminals` |
| `mch.terminal.unbind` | 1 | `POST /v1/mch/terminals/unbind` |
| `mch.terminal.write` | 1 | `POST /v1/mch/terminals` |
| `mch.ticket.create` | 1 | `POST /v1/mch/tickets` |
| `mch.ticket.detail` | 1 | `GET /v1/mch/tickets/detail` |
| `mch.ticket.read` | 1 | `GET /v1/mch/tickets` |
| `mch.ticket.reply` | 1 | `POST /v1/mch/tickets/reply` |
| `mch.trade.detail` | 1 | `GET /v1/mch/trades/detail` |
| `mch.trade.export` | 1 | `POST /v1/mch/trades/export` |
| `mch.trade.read` | 1 | `GET /v1/mch/trades` |
| `merchant.apply.review` | 1 | `POST /v1/admin/mch/apply/advance` |
| `merchant.applyment.read` | 1 | `GET /v1/admin/mch/applyments` |
| `merchant.direct.detail` | 1 | `GET /v1/admin/dm/detail` |
| `merchant.direct.export` | 1 | `POST /v1/admin/dm/export` |
| `merchant.direct.read` | 1 | `GET /v1/admin/dm` |
| `merchant.entity.read` | 1 | `GET /v1/admin/merchant/entity/{type}` |
| `merchant.entitytype.read` | 1 | `GET /v1/admin/merchant/entity-types` |
| `merchant.profile.detail` | 1 | `GET /v1/admin/mch/detail` |
| `merchant.profile.export` | 1 | `POST /v1/admin/mch/export` |
| `merchant.profile.page` | 1 | `GET /v1/admin/mch/page` |
| `merchant.profile.read` | 1 | `GET /v1/admin/mch/list` |
| `merchant.profile.review` | 1 | `POST /v1/admin/mch/review` |
| `merchant.profile.write` | 1 | `POST /v1/admin/merchant/entity/{type}` |
| `notify.endpoint.write` | 1 | `POST /v1/admin/notify/endpoint/status` |
| `notify.message.read` | 1 | `GET /v1/admin/notify/messages` |
| `notify.message.resend` | 1 | `POST /v1/admin/notify/resend` |
| `open.app.detail` | 1 | `GET /v1/admin/open/apps/detail` |
| `open.app.options` | 1 | `GET /v1/admin/open/apps/options` |
| `open.app.read` | 1 | `GET /v1/admin/open/apps` |
| `open.app.status` | 1 | `POST /v1/admin/open/apps/status` |
| `risk.aml.read` | 1 | `GET /v1/admin/risk/aml` |
| `risk.aml.write` | 1 | `POST /v1/admin/risk/aml/report` |
| `risk.disposition.read` | 1 | `GET /v1/admin/risk/dispositions` |
| `risk.disposition.write` | 1 | `POST /v1/admin/risk/disposition` |
| `risk.evaluate` | 1 | `POST /v1/admin/risk/evaluate` |
| `risk.evidence.read` | 1 | `GET /v1/admin/risk/evidences` |
| `risk.evidence.write` | 1 | `POST /v1/admin/risk/evidence` |
| `risk.hold.check` | 1 | `GET /v1/admin/risk/hold/check` |
| `risk.hold.read` | 1 | `GET /v1/admin/risk/holds` |
| `risk.hold.release` | 1 | `POST /v1/admin/risk/hold/release` |
| `risk.hold.write` | 1 | `POST /v1/admin/risk/hold` |
| `risk.inspection.read` | 1 | `GET /v1/admin/risk/inspections` |
| `risk.inspection.write` | 1 | `POST /v1/admin/risk/inspection` |
| `risk.judicial.execute` | 1 | `POST /v1/admin/risk/judicial/execute` |
| `risk.judicial.read` | 1 | `GET /v1/admin/risk/judicial` |
| `risk.judicial.write` | 1 | `POST /v1/admin/risk/judicial` |
| `risk.level.assess` | 1 | `POST /v1/admin/risk/level/assess` |
| `risk.level.history` | 1 | `GET /v1/admin/risk/levels/{tenantId}/{mchNo}/history` |
| `risk.level.read` | 1 | `GET /v1/admin/risk/levels/{tenantId}/{mchNo}` |
| `risk.level.write` | 1 | `POST /v1/admin/risk/level/change` |
| `risk.list.read` | 1 | `GET /v1/admin/risk/lists` |
| `risk.list.remove` | 1 | `POST /v1/admin/risk/list/remove` |
| `risk.list.write` | 1 | `POST /v1/admin/risk/list` |
| `risk.rule.detail` | 1 | `GET /v1/admin/risk/rules/detail` |
| `risk.rule.disable` | 1 | `POST /v1/admin/risk/rule/disable` |
| `risk.rule.options` | 1 | `GET /v1/admin/risk/rules/options` |
| `risk.rule.read` | 1 | `GET /v1/admin/risk/rules` |
| `risk.rule.rollback` | 1 | `POST /v1/admin/risk/rule/rollback` |
| `risk.rule.update` | 1 | `POST /v1/admin/risk/rule` |
| `route.decision.read` | 1 | `POST /v1/admin/route/decide` |
| `route.degrade.read` | 1 | `GET /v1/admin/route/degrades` |
| `route.degrade.write` | 1 | `POST /v1/admin/route/degrade` |
| `route.recover.write` | 1 | `POST /v1/admin/route/recover` |
| `route.rule.detail` | 1 | `GET /v1/admin/route/rules/detail` |
| `route.rule.options` | 1 | `GET /v1/admin/route/rules/options` |
| `route.rule.read` | 1 | `GET /v1/admin/route/rules` |
| `route.rule.status` | 1 | `POST /v1/admin/route/rules/status` |
| `route.rule.write` | 1 | `POST /v1/admin/route/rule` |
| `route.weight.read` | 1 | `GET /v1/admin/route/weights` |
| `route.weight.write` | 1 | `POST /v1/admin/route/weight` |
| `saas.bill.adjust` | 1 | `POST /v1/admin/govern/saas/bill/dispute-adjust` |
| `saas.bill.detail` | 1 | `GET /v1/admin/govern/saas/bills/detail` |
| `saas.bill.export` | 1 | `POST /v1/admin/govern/saas/bills/export` |
| `saas.bill.page` | 1 | `GET /v1/admin/govern/saas/bills` |
| `saas.bill.paid` | 1 | `POST /v1/admin/govern/saas/bill/paid` |
| `saas.bill.void` | 1 | `POST /v1/admin/govern/saas/bill/void` |
| `saas.bill.write` | 1 | `POST /v1/admin/govern/saas/bill` |
| `saas.plan.detail` | 1 | `GET /v1/admin/govern/plans/detail` |
| `saas.plan.read` | 1 | `GET /v1/admin/govern/plans` |
| `saas.plan.write` | 1 | `POST /v1/admin/govern/plans` |
| `saas.renewal.detail` | 1 | `GET /v1/admin/govern/saas/renewals/detail` |
| `saas.renewal.export` | 1 | `POST /v1/admin/govern/saas/renewals/export` |
| `saas.renewal.page` | 1 | `GET /v1/admin/govern/saas/renewals` |
| `saas.subscription.write` | 1 | `POST /v1/admin/govern/saas/subscribe` |
| `saas.tenant.close` | 1 | `POST /v1/admin/govern/tenants/close` |
| `saas.tenant.detail` | 1 | `GET /v1/admin/govern/tenants/detail` |
| `saas.tenant.export` | 1 | `POST /v1/admin/govern/tenants/export` |
| `saas.tenant.page` | 1 | `GET /v1/admin/govern/tenants` |
| `saas.tenant.read` | 1 | `GET /v1/admin/govern/entitlements` |
| `saas.tenant.status` | 1 | `POST /v1/admin/govern/tenants/status` |
| `saas.usage.write` | 1 | `POST /v1/admin/govern/saas/usage` |
| `sp.agent.create` | 1 | `POST /v1/partner/agents` |
| `sp.agent.read` | 1 | `GET /v1/partner/agents` |
| `sp.agent.status` | 1 | `POST /v1/partner/agents/status` |
| `sp.announcement.read` | 1 | `GET /v1/partner/announcements` |
| `sp.home.read` | 1 | `GET /v1/partner/home` |
| `sp.invoice.apply` | 1 | `POST /v1/partner/invoices` |
| `sp.invoice.detail` | 1 | `GET /v1/partner/invoices/detail` |
| `sp.invoice.read` | 1 | `GET /v1/partner/invoices` |
| `sp.merchant.apply` | 1 | `POST /v1/partner/merchants/apply` |
| `sp.merchant.change` | 1 | `POST /v1/partner/merchants/change` |
| `sp.merchant.detail` | 1 | `GET /v1/partner/merchants/detail` |
| `sp.merchant.read` | 1 | `GET /v1/partner/merchants` |
| `sp.merchant.review` | 1 | `POST /v1/partner/merchants/review` |
| `sp.profile.detail` | 1 | `GET /v1/admin/sp/detail` |
| `sp.profile.export` | 1 | `POST /v1/admin/sp/export` |
| `sp.profile.read` | 1 | `GET /v1/admin/sp` |
| `sp.profile.review` | 1 | `POST /v1/admin/sp/review` |
| `sp.profile.self.read` | 1 | `GET /v1/partner/profile` |
| `sp.profile.submit` | 1 | `POST /v1/partner/profile/submit` |
| `sp.profile.update` | 1 | `POST /v1/partner/profile` |
| `sp.profit.detail` | 1 | `GET /v1/partner/profits/detail` |
| `sp.profit.read` | 1 | `GET /v1/partner/profits` |
| `sp.promoter.create` | 1 | `POST /v1/partner/promoters` |
| `sp.promoter.read` | 1 | `GET /v1/partner/promoters` |
| `sp.promoter.relation.read` | 1 | `GET /v1/partner/promoters/relations` |
| `sp.promoter.status` | 1 | `POST /v1/partner/promoters/status` |
| `sp.route.view` | 1 | `POST /v1/partner/route-view` |
| `sp.settlement.detail` | 1 | `GET /v1/partner/settlements/detail` |
| `sp.settlement.read` | 1 | `GET /v1/partner/settlements` |
| `sp.source.detail` | 1 | `GET /v1/partner/sources/detail` |
| `sp.source.read` | 1 | `GET /v1/partner/sources` |
| `sp.ticket.create` | 1 | `POST /v1/partner/tickets` |
| `sp.ticket.detail` | 1 | `GET /v1/partner/tickets/detail` |
| `sp.ticket.read` | 1 | `GET /v1/partner/tickets` |
| `sp.ticket.reply` | 1 | `POST /v1/partner/tickets/reply` |
| `trade.abnormal.read` | 1 | `GET /v1/admin/trade/abnormals` |
| `trade.abnormal.write` | 1 | `POST /v1/admin/trade/abnormal/close` |
| `trade.order.close` | 1 | `POST /v1/admin/trade/orders/close` |
| `trade.order.detail` | 1 | `GET /v1/admin/trade/orders/detail` |
| `trade.order.export` | 1 | `POST /v1/admin/trade/orders/export` |
| `trade.order.page` | 1 | `GET /v1/admin/trade/orders` |

## 4. Schema 字段目录

> 类型列：`ref:<Name>` 引用、`array<…>` 数组、`object` 内嵌对象、`enum(…)` 枚举、`map` 字典、`integer(int64)` 等。

### `AbnormalOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `payNo` | string |  |  |
| `tenantId` | string |  |  |
| `poolType` | string |  |  |
| `firstSeenAt` | string(date-time) |  |  |
| `deadlineAt` | string(date-time) |  |  |
| `queryCount` | integer(int32) |  |  |
| `lastQueryAt` | string(date-time) |  |  |
| `status` | string |  |  |
| `handler` | string |  |  |
| `resolution` | string |  |  |
| `reasonCode` | string |  |  |
| `closedAt` | string(date-time) |  |  |

### `AccountBalancePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `accountNo` | string |  |  |
| `tenantId` | string |  |  |
| `accountType` | string |  |  |
| `currency` | string |  |  |
| `balance` | integer(int64) |  |  |
| `available` | integer(int64) |  |  |
| `frozen` | integer(int64) |  |  |
| `inTransit` | integer(int64) |  |  |
| `lastFlowNo` | string |  |  |
| `lastCheckAt` | string(date-time) |  |  |

### `AccountFlowPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `flowNo` | string |  |  |
| `accountNo` | string |  |  |
| `tenantId` | string |  |  |
| `bizType` | string |  |  |
| `direction` | string |  |  |
| `amount` | integer(int64) |  |  |
| `availableBefore` | integer(int64) |  |  |
| `availableAfter` | integer(int64) |  |  |
| `frozenBefore` | integer(int64) |  |  |
| `frozenAfter` | integer(int64) |  |  |
| `inTransitBefore` | integer(int64) |  |  |
| `inTransitAfter` | integer(int64) |  |  |
| `refNo` | string |  |  |
| `reasonCode` | string |  |  |
| `operator` | string |  |  |
| `reviewer` | string |  |  |
| `dictVersion` | string |  |  |
| `ruleVersion` | string |  |  |
| `occurredAt` | string(date-time) |  |  |

### `AckAlertRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `alertNo` | string |  |  |
| `handler` | string |  |  |

### `AddListCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `listType` | string |  |  |
| `objectType` | string |  |  |
| `objectValue` | string |  |  |
| `objectMask` | string |  |  |
| `scope` | string |  |  |
| `tenantId` | string |  |  |
| `source` | string |  |  |
| `effectiveFrom` | string(date-time) |  |  |
| `expireAt` | string(date-time) |  |  |

### `AgentCreateCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `parentNo` | string |  |  |
| `childNo` | string |  |  |
| `level` | integer(int32) |  |  |
| `path` | string |  |  |

### `AgentStatusRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `relationNo` | string |  |  |
| `status` | string |  |  |

### `AgentView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `relationNo` | string |  |  |
| `spNo` | string |  |  |
| `parentNo` | string |  |  |
| `childNo` | string |  |  |
| `level` | integer(int32) |  |  |
| `status` | string |  |  |
| `inviteCode` | string |  |  |
| `boundMchCount` | integer(int64) |  |  |

### `AlertRecordPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `alertNo` | string |  |  |
| `level` | string |  |  |
| `ruleCode` | string |  |  |
| `objectRef` | string |  |  |
| `firedAt` | string(date-time) |  |  |
| `ackedAt` | string(date-time) |  |  |
| `resolvedAt` | string(date-time) |  |  |
| `handler` | string |  |  |
| `notifyChannels` | string |  |  |

### `AmlReportPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `reportNo` | string |  |  |
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `reportType` | string |  |  |
| `amount` | integer(int64) |  |  |
| `txRefs` | string |  |  |
| `receiver` | string |  |  |
| `submittedAt` | string(date-time) |  |  |
| `status` | string |  |  |

### `AnnouncementActionRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `ann_no` | string |  |  |

### `AnnouncementPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `annNo` | string |  |  |
| `scope` | string |  |  |
| `tenantId` | string |  |  |
| `title` | string |  |  |
| `contentRef` | string |  |  |
| `publishAt` | string(date-time) |  |  |
| `expireAt` | string(date-time) |  |  |
| `status` | string |  |  |

### `AnnouncementPublishRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `ann_no` | string |  |  |
| `publish_at` | string(date-time) |  |  |

### `AnnouncementSaveRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `ann_no` | string |  |  |
| `scope` | string |  |  |
| `tenant_id` | string |  |  |
| `title` | string |  |  |
| `content_ref` | string |  |  |
| `publish_at` | string(date-time) |  |  |
| `expire_at` | string(date-time) |  |  |

### `AppCreateRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `appId` | string |  |  |
| `appName` | string |  |  |
| `notifyUrl` | string |  |  |
| `sceneCodes` | string |  |  |
| `ipWhitelist` | string |  |  |

### `AppidCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `sourceNo` | string |  |  |
| `ownerTenantId` | string |  |  |
| `spAppid` | string |  |  |
| `subAppid` | string |  |  |
| `bindStatus` | string |  |  |

### `ApplyCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `mchNo` | string |  |  |
| `spNo` | string |  |  |
| `channelCode` | string |  |  |
| `sceneCode` | string |  |  |
| `sourceNo` | string |  |  |
| `categoryCode` | string |  |  |
| `mchName` | string |  |  |
| `contractType` | string |  |  |

### `ApplyRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `payNo` | string |  |  |
| `outRefundNo` | string |  |  |
| `amount` | integer(int64) |  |  |
| `reasonCode` | string |  |  |

### `ApplyView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `applyNo` | string |  |  |
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `spNo` | string |  |  |
| `entryMode` | string |  |  |
| `step` | string |  |  |
| `status` | string |  |  |
| `platformExplain` | string |  |  |

### `AppRotateRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `appId` | string |  |  |

### `ApprovalDecisionRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `approval_no` | string |  |  |
| `decision` | string |  |  |
| `comment` | string |  |  |

### `ApprovalOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `approvalNo` | string |  |  |
| `bizType` | string |  |  |
| `refNo` | string |  |  |
| `tenantId` | string |  |  |
| `amount` | integer(int64) |  |  |
| `status` | string |  |  |
| `submitter` | string |  |  |
| `currentNode` | integer(int32) |  |  |
| `submittedAt` | string(date-time) |  |  |
| `finishedAt` | string(date-time) |  |  |

### `AppStatusRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `appId` | string |  |  |
| `status` | string |  |  |

### `AppView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `appId` | string |  |  |
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `appName` | string |  |  |
| `status` | string |  |  |
| `signType` | string |  |  |
| `webhookStatus` | string |  |  |

### `AssessCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `operator` | string |  |  |
| `basis` | string |  |  |
| `complaint` | boolean |  |  |
| `offsite` | boolean |  |  |
| `multiSubject` | boolean |  |  |
| `licenseReady` | boolean |  |  |
| `score` | integer(int32) |  |  |

### `BatchView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `batchNo` | string |  |  |
| `period` | string(date) |  |  |
| `diffCount` | integer(int64) |  |  |
| `status` | string |  |  |

### `BillExportRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `period` | string |  |  |

### `Candidate`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sourceNo` | string |  |  |
| `channelCode` | string |  |  |
| `costFen` | integer(int64) |  |  |
| `weight` | integer(int32) |  |  |

### `CapabilityCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `channelCode` | string |  |  |
| `sceneCode` | string |  |  |
| `supported` | integer(int32) |  |  |
| `limitTier` | string |  |  |
| `settleMode` | string |  |  |
| `version` | string |  |  |
| `effectiveFrom` | string(date-time) |  |  |

### `CapacityCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `sourceNo` | string |  |  |
| `ownerTenantId` | string |  |  |
| `singleLimit` | integer(int64) |  |  |
| `dailyLimit` | integer(int64) |  |  |
| `monthlyLimit` | integer(int64) |  |  |
| `tpsLimit` | integer(int32) |  |  |
| `warnThreshold` | integer(int32) |  |  |
| `tempLimit` | integer(int64) |  |  |
| `tempExpireAt` | string(date-time) |  |  |

### `CategoryCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `categoryCode` | string |  |  |
| `categoryName` | string |  |  |
| `mcc` | string |  |  |
| `parentCode` | string |  |  |
| `rateFloor` | integer(int32) |  |  |
| `rateCap` | integer(int32) |  |  |
| `limitDaily` | integer(int64) |  |  |
| `forbidden` | integer(int32) |  |  |
| `status` | string |  |  |

### `CategoryPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `categoryCode` | string |  |  |
| `categoryName` | string |  |  |
| `mcc` | string |  |  |
| `parentCode` | string |  |  |
| `rateFloor` | integer(int32) |  |  |
| `rateCap` | integer(int32) |  |  |
| `limitDaily` | integer(int64) |  |  |
| `forbidden` | integer(int32) |  |  |
| `status` | string |  |  |

### `ChangeCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `targetLevel` | string |  |  |
| `score` | integer(int32) |  |  |
| `basis` | string |  |  |
| `operator` | string |  |  |
| `manual` | boolean |  |  |

### `ChangePasswordRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `oldPassword` | string |  |  |
| `newPassword` | string |  |  |

### `ChannelCapabilityPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `channelCode` | string |  |  |
| `sceneCode` | string |  |  |
| `supported` | integer(int32) |  |  |
| `limitTier` | string |  |  |
| `settleMode` | string |  |  |
| `version` | string |  |  |
| `effectiveFrom` | string(date-time) |  |  |

### `ChannelMaintainWindowPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `channelCode` | string |  |  |
| `windowStart` | string(date-time) |  |  |
| `windowEnd` | string(date-time) |  |  |
| `scopeJson` | string |  |  |
| `reason` | string |  |  |
| `status` | string |  |  |

### `ChannelStatusMapPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `channelCode` | string |  |  |
| `rawCode` | string |  |  |
| `platformStatus` | string |  |  |
| `retryable` | integer(int32) |  |  |
| `mappedVersion` | string |  |  |
| `reason` | string |  |  |
| `effectiveFrom` | string(date-time) |  |  |

### `ChannelStatusRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `channel_code` | string |  |  |
| `status` | string |  |  |

### `ChannelView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `channelCode` | string |  |  |
| `channelName` | string |  |  |
| `channelType` | string |  |  |
| `coopLevel` | string |  |  |
| `status` | string |  |  |
| `sortNo` | integer(int32) |  |  |

### `CloseAbnormalRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `payNo` | string |  |  |
| `poolType` | string |  |  |
| `resolution` | string |  |  |
| `reasonCode` | string |  |  |

### `CloseOrderRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `payNo` | string |  |  |

### `CloseRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `payNo` | string |  |  |

### `ConfigItemPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `configNo` | string |  |  |
| `scopeType` | string |  |  |
| `scopeRef` | string |  |  |
| `configKey` | string |  |  |
| `configValue` | string |  |  |
| `hotReload` | integer(int32) |  |  |
| `version` | integer(int32) |  |  |
| `status` | string |  |  |

### `CostCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `channelCode` | string |  |  |
| `ownerTenantId` | string |  |  |
| `sourceNo` | string |  |  |
| `versionNo` | string |  |  |
| `effectiveFrom` | string(date-time) |  |  |
| `itemsJson` | string |  |  |
| `approvedBy` | string |  |  |
| `visibleScope` | string |  |  |

### `CostVersionPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `channelCode` | string |  |  |
| `ownerTenantId` | string |  |  |
| `sourceNo` | string |  |  |
| `versionNo` | string |  |  |
| `effectiveFrom` | string(date-time) |  |  |
| `itemsJson` | string |  |  |
| `status` | string |  |  |
| `approvedBy` | string |  |  |
| `visibleScope` | string |  |  |

### `CreateCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `operator` | string |  |  |
| `reason` | string |  |  |
| `deadline` | string(date-time) |  |  |
| `scope` | string |  |  |
| `scopeValue` | string |  |  |

### `CreateTicketRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `ticketType` | string |  |  |
| `tenantId` | string |  |  |
| `priority` | string |  |  |
| `source` | string |  |  |
| `subject` | string |  |  |

### `Definition`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `category` | string |  |  |
| `financial` | boolean |  |  |
| `dimension` | string |  |  |
| `cron` | string |  |  |

### `DegradeSwitchPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `switchCode` | string |  |  |
| `scopeType` | string |  |  |
| `scopeValue` | string |  |  |
| `level` | string |  |  |
| `reason` | string |  |  |
| `triggeredBy` | string |  |  |
| `triggeredAt` | string(date-time) |  |  |
| `recoveredAt` | string(date-time) |  |  |
| `recoverReason` | string |  |  |
| `autoRecover` | integer(int32) |  |  |

### `DirectMchView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `mchName` | string |  |  |
| `status` | string |  |  |
| `settleMode` | string |  |  |
| `channelCode` | string |  |  |
| `combinePayEnabled` | integer(int32) |  |  |

### `DisableRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `ruleNo` | string |  |  |

### `DispositionRecordPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `dispositionNo` | string |  |  |
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `operator` | string |  |  |
| `reason` | string |  |  |
| `deadline` | string(date-time) |  |  |
| `scope` | string |  |  |
| `scopeValue` | string |  |  |

### `Elimination`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sourceNo` | string |  |  |
| `step` | string |  |  |
| `reason` | string |  |  |

### `EndpointStatusRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `endpointNo` | string |  |  |
| `subscribe` | boolean |  |  |

### `EvidencePackagePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `packageNo` | string |  |  |
| `holdNo` | string |  |  |
| `tenantId` | string |  |  |
| `scope` | string |  |  |
| `rowCnt` | integer(int32) |  |  |
| `fileRef` | string |  |  |
| `fileHash` | string |  |  |
| `generatedBy` | string |  |  |
| `approvedBy` | string |  |  |
| `purpose` | string |  |  |
| `generatedAt` | string(date-time) |  |  |

### `ExecuteRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `jobCode` | string |  |  |
| `shardNo` | integer(int32) |  |  |

### `ExportTaskPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `exportNo` | string |  |  |
| `tenantId` | string |  |  |
| `exportType` | string |  |  |
| `filterJson` | string |  |  |
| `rowCnt` | integer(int32) |  |  |
| `fileRef` | string |  |  |
| `status` | string |  |  |
| `createdBy` | string |  |  |
| `finishedAt` | string(date-time) |  |  |

### `FinishRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `jobNo` | string |  |  |
| `status` | string |  |  |
| `total` | integer(int32) |  |  |
| `fail` | integer(int32) |  |  |
| `costMs` | integer(int32) |  |  |

### `GenerateCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `holdNo` | string |  |  |
| `scope` | string |  |  |
| `rowCnt` | integer(int32) |  |  |
| `fileRef` | string |  |  |
| `fileHash` | string |  |  |
| `generatedBy` | string |  |  |
| `approvedBy` | string |  |  |
| `purpose` | string |  |  |
| `generatorRoles` | array<string> |  |  |

### `Hit`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `ruleNo` | string |  |  |
| `ruleVersion` | string |  |  |
| `action` | string |  |  |
| `hitValue` | string |  |  |
| `hitType` | string |  |  |

### `HomeVo`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `period` | string |  |  |
| `merchantCount` | integer(int64) |  |  |
| `tradeAmountFen` | integer(int64) |  |  |
| `tradeCount` | integer(int64) |  |  |
| `abnormalPending` | integer(int64) |  |  |
| `profitPendingFen` | integer(int64) |  |  |
| `profitPendingCount` | integer(int64) |  |  |

### `InspectCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `inspectType` | string |  |  |
| `triggerRef` | string |  |  |
| `result` | string |  |  |
| `findings` | string |  |  |
| `inspector` | string |  |  |
| `inspectedAt` | string(date-time) |  |  |

### `InvoiceApplyRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `scope` | string |  |  |
| `period` | string |  |  |
| `amount` | integer(int64) |  |  |
| `taxRateBp` | integer(int32) |  |  |
| `buyerName` | string |  |  |
| `requestNo` | string |  |  |

### `InvoicePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `invoiceNo` | string |  |  |
| `tenantId` | string |  |  |
| `invoiceType` | string |  |  |
| `originInvoiceNo` | string |  |  |
| `scope` | string |  |  |
| `period` | string |  |  |
| `requestNo` | string |  |  |
| `amount` | integer(int64) |  |  |
| `taxRateBp` | integer(int32) |  |  |
| `taxAmount` | integer(int64) |  |  |
| `buyerName` | string |  |  |
| `status` | string |  |  |
| `requestedAt` | string(date-time) |  |  |
| `issuedAt` | string(date-time) |  |  |
| `deliveredAt` | string(date-time) |  |  |
| `fileRef` | string |  |  |

### `IssueInvoiceRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `invoiceNo` | string |  |  |
| `invoiceType` | string |  |  |
| `originInvoiceNo` | string |  |  |
| `scope` | string |  |  |
| `period` | string |  |  |
| `amount` | integer(int64) |  |  |
| `taxRateBp` | integer(int32) |  |  |
| `buyerName` | string |  |  |

### `JobRecordPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `jobNo` | string |  |  |
| `jobCode` | string |  |  |
| `shardNo` | integer(int32) |  |  |
| `plannedAt` | string(date-time) |  |  |
| `startedAt` | string(date-time) |  |  |
| `finishedAt` | string(date-time) |  |  |
| `totalCnt` | integer(int32) |  |  |
| `failCnt` | integer(int32) |  |  |
| `costMs` | integer(int32) |  |  |
| `status` | string |  |  |
| `rerunOf` | string |  |  |

### `JudicialAssistPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `assistNo` | string |  |  |
| `holdNo` | string |  |  |
| `requester` | string |  |  |
| `docRef` | string |  |  |
| `scope` | string |  |  |
| `executedAt` | string(date-time) |  |  |
| `executor1` | string |  |  |
| `executor2` | string |  |  |
| `result` | string |  |  |
| `recordRef` | string |  |  |

### `JudicialExecuteRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `assistNo` | string |  |  |
| `executor1` | string |  |  |
| `executor2` | string |  |  |
| `result` | string |  |  |
| `recordRef` | string |  |  |

### `LedgerLegRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `accountNo` | string |  |  |
| `accountCode` | string |  |  |
| `direction` | string |  |  |
| `amountFen` | integer(int64) |  |  |

### `LedgerPostRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `legs` | array<ref:LedgerLegRequest> |  |  |
| `adjustNo` | string |  | 调账单号，手工过账必填 |
| `reasonCode` | string |  | 调账原因码，手工过账必填 |
| `reviewer` | string |  | 复核人，不得与操作人相同 |

### `LegalHoldPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `holdNo` | string |  |  |
| `tenantId` | string |  |  |
| `scopeType` | string |  |  |
| `scopeRef` | string |  |  |
| `blockTargets` | string |  |  |
| `reason` | string |  |  |
| `authority` | string |  |  |
| `docRef` | string |  |  |
| `registeredAt` | string(date-time) |  |  |
| `releasedAt` | string(date-time) |  |  |
| `approver` | string |  |  |
| `status` | string |  |  |

### `LevelState`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `grade` | enum(LOW, MID, HIGH) |  |  |
| `raw` | string |  |  |
| `changedAt` | string(date-time) |  |  |
| `policy` | ref:RiskPolicy |  |  |

### `Line`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `payNo` | string |  |  |
| `channelTradeNo` | string |  |  |
| `amount` | integer(int64) |  |  |
| `fee` | integer(int64) |  |  |
| `status` | string |  |  |

### `LineRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `payNo` | string |  |  |
| `channelTradeNo` | string |  |  |
| `amount` | integer(int64) |  |  |
| `fee` | integer(int64) |  |  |
| `status` | string |  |  |

### `LoginRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantCode` | string |  |  |
| `account` | string |  |  |
| `password` | string |  |  |
| `entry` | enum(MGMT, PARTNER, MCH, DM, CASHIER) |  |  |

### `LoginResponse`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `accountId` | string |  |  |
| `tenantId` | string |  |  |
| `tenantCode` | string |  |  |
| `entry` | enum(MGMT, PARTNER, MCH, DM, CASHIER) |  |  |
| `roles` | array<string> |  |  |
| `permissions` | array<string> |  |  |
| `dataScope` | string |  |  |
| `readonly` | boolean |  |  |
| `pwdMustChange` | boolean |  |  |

### `MchChangeView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `changeNo` | string |  |  |
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `changeType` | string |  |  |
| `materialDocRef` | string |  |  |
| `rateVersionNo` | string |  |  |
| `status` | string |  |  |
| `operator` | string |  |  |

### `MchProfileUpdate`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `mchName` | string |  |  |
| `categoryCode` | string |  |  |

### `MchView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `mchNo` | string |  |  |
| `tenantId` | string |  |  |
| `mchName` | string |  |  |
| `spNo` | string |  |  |
| `entryMode` | string |  |  |
| `categoryCode` | string |  |  |
| `status` | string |  |  |
| `riskLevel` | string |  |  |
| `applyNo` | string |  |  |
| `applyStep` | string |  |  |
| `applyStatus` | string |  |  |

### `OptionView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `name` | string |  |  |

### `OrderView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `payNo` | string |  |  |
| `outTradeNo` | string |  |  |
| `mchNo` | string |  |  |
| `appId` | string |  |  |
| `scene` | string |  |  |
| `amount` | integer(int64) |  |  |
| `fee` | integer(int64) |  |  |
| `paidAmount` | integer(int64) |  |  |
| `channelCode` | string |  |  |
| `sourceNo` | string |  |  |
| `status` | string |  |  |
| `channelStatus` | string |  |  |
| `expireAt` | string(date-time) |  |  |
| `paidAt` | string(date-time) |  |  |
| `createdAt` | string(date-time) |  |  |

### `OutboxMessagePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `messageNo` | string |  |  |
| `tenantId` | string |  |  |
| `aggregateType` | string |  |  |
| `aggregateId` | string |  |  |
| `eventType` | string |  |  |
| `payloadJson` | string |  |  |
| `status` | string |  |  |
| `retryCount` | integer(int32) |  |  |
| `nextRetryAt` | string(date-time) |  |  |
| `publishedAt` | string(date-time) |  |  |
| `lastError` | string |  |  |

### `PageResultAbnormalOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `list` | array<ref:AbnormalOrderPO> |  |  |
| `total` | integer(int64) |  |  |
| `hasMore` | boolean |  |  |

### `PageResultAgentView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `list` | array<ref:AgentView> |  |  |
| `total` | integer(int64) |  |  |
| `hasMore` | boolean |  |  |

### `PageResultAnnouncementPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `list` | array<ref:AnnouncementPO> |  |  |
| `total` | integer(int64) |  |  |
| `hasMore` | boolean |  |  |

### `PageResultAppView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `list` | array<ref:AppView> |  |  |
| `total` | integer(int64) |  |  |
| `hasMore` | boolean |  |  |

### `PageResultDirectMchView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `list` | array<ref:DirectMchView> |  |  |
| `total` | integer(int64) |  |  |
| `hasMore` | boolean |  |  |

### `PageResultMapStringObject`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `list` | array<map> |  |  |
| `total` | integer(int64) |  |  |
| `hasMore` | boolean |  |  |

### `PageResultMchView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `list` | array<ref:MchView> |  |  |
| `total` | integer(int64) |  |  |
| `hasMore` | boolean |  |  |

### `PageResultOrderView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `list` | array<ref:OrderView> |  |  |
| `total` | integer(int64) |  |  |
| `hasMore` | boolean |  |  |

### `PageResultPromoterRelationView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `list` | array<ref:PromoterRelationView> |  |  |
| `total` | integer(int64) |  |  |
| `hasMore` | boolean |  |  |

### `PageResultPromoterView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `list` | array<ref:PromoterView> |  |  |
| `total` | integer(int64) |  |  |
| `hasMore` | boolean |  |  |

### `PageResultSaasBillPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `list` | array<ref:SaasBillPO> |  |  |
| `total` | integer(int64) |  |  |
| `hasMore` | boolean |  |  |

### `PageResultSpView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `list` | array<ref:SpView> |  |  |
| `total` | integer(int64) |  |  |
| `hasMore` | boolean |  |  |

### `PageResultTenantLifecyclePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `list` | array<ref:TenantLifecyclePO> |  |  |
| `total` | integer(int64) |  |  |
| `hasMore` | boolean |  |  |

### `PageResultTradeOrderVo`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `list` | array<ref:TradeOrderVo> |  |  |
| `total` | integer(int64) |  |  |
| `hasMore` | boolean |  |  |

### `ParamCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `sourceNo` | string |  |  |
| `ownerTenantId` | string |  |  |
| `spMchNo` | string |  |  |
| `keyPlain` | string |  | 明文密钥，服务端加密后落库 |
| `certPlain` | string |  | 明文证书，服务端加密后落库 |
| `certExpireAt` | string(date-time) |  |  |
| `notifyUrl` | string |  |  |
| `timeoutMs` | integer(int32) |  |  |
| `retryTimes` | integer(int32) |  |  |
| `paramVersion` | string |  |  |

### `ParamView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sourceNo` | string |  |  |
| `spMchNo` | string |  |  |
| `keyTail` | string |  |  |
| `certExpireAt` | string(date-time) |  |  |
| `notifyUrl` | string |  |  |
| `timeoutMs` | integer(int32) |  |  |
| `retryTimes` | integer(int32) |  |  |
| `paramVersion` | string |  |  |

### `ParseFileRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `channelCode` | string |  |  |
| `settleDate` | string(date) |  |  |
| `fileName` | string |  |  |
| `content` | string |  |  |

### `ParseResult`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `file` | ref:ReconFilePO |  |  |
| `lines` | array<ref:Line> |  |  |

### `PartnerMerchantChangeRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `mchNo` | string |  |  |
| `changeType` | string |  |  |
| `materialDocRef` | string |  |  |
| `rateVersionNo` | string |  |  |

### `PartnerMerchantReviewRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `applyNo` | string |  |  |
| `decision` | string |  |  |
| `reason` | string |  |  |

### `PartnerPromoterCreateRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `name` | string |  |  |

### `PartnerPromoterStatusRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `promoterNo` | string |  |  |
| `status` | string |  |  |

### `PartnerRouteCandidateVo`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sourceNo` | string |  |  |
| `channelCode` | string |  |  |

### `PartnerRouteDecisionVo`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `ok` | boolean |  |  |
| `selectedSourceNo` | string |  |  |
| `selectedChannelCode` | string |  |  |
| `noRouteReason` | string |  |  |
| `candidates` | array<ref:PartnerRouteCandidateVo> |  |  |
| `eliminated` | array<ref:PartnerRouteEliminationVo> |  |  |
| `elapsedMs` | integer(int64) |  |  |

### `PartnerRouteEliminationVo`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sourceNo` | string |  |  |
| `step` | string |  |  |
| `reason` | string |  |  |

### `PartnerRouteRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `mchNo` | string |  |  |
| `channelCode` | string |  |  |
| `scene` | string |  |  |
| `categoryCode` | string |  |  |
| `amountFen` | integer(int64) |  |  |
| `requestKey` | string |  |  |

### `PartnerTicketReplyRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `ticketNo` | string |  |  |
| `content` | string |  |  |

### `PayoutActionRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `payoutNo` | string |  |  |

### `PayoutCreateRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `settleNo` | string |  |  |
| `amount` | integer(int64) |  |  |
| `payeeAccountNo` | string |  |  |
| `mchNo` | string |  |  |
| `accountNo` | string |  |  |

### `PayoutOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `payoutNo` | string |  |  |
| `settleNo` | string |  |  |
| `tenantId` | string |  |  |
| `amount` | integer(int64) |  |  |
| `payeeAccountNo` | string |  |  |
| `status` | string |  |  |
| `reviewer1` | string |  |  |
| `reviewer2` | string |  |  |
| `mchNo` | string |  |  |
| `accountNo` | string |  |  |
| `submittedAt` | string(date-time) |  |  |
| `paidAt` | string(date-time) |  |  |
| `failCount` | integer(int32) |  |  |
| `failReason` | string |  |  |

### `PayoutReviewRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `payoutNo` | string |  |  |
| `reviewer2` | string |  |  |

### `PostResult`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `voucherNo` | string |  |  |
| `totalFen` | integer(int64) |  |  |

### `ProfileSubmitView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `spNo` | string |  |  |
| `tenantId` | string |  |  |
| `submitStatus` | string |  |  |
| `submittedAt` | string(date-time) |  |  |

### `ProfitBillPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `billNo` | string |  |  |
| `profitNo` | string |  |  |
| `tenantId` | string |  |  |
| `amount` | integer(int64) |  |  |
| `payChannel` | string |  |  |
| `status` | string |  |  |
| `paidAt` | string(date-time) |  |  |
| `failReason` | string |  |  |
| `voucherNo` | string |  |  |

### `ProfitBillRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `profitNo` | string |  |  |
| `payChannel` | string |  |  |

### `ProfitConfirmRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `profitNo` | string |  |  |

### `ProfitOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `profitNo` | string |  |  |
| `tenantId` | string |  |  |
| `period` | string |  |  |
| `spNo` | string |  |  |
| `agentLevel` | integer(int32) |  |  |
| `baseAmount` | integer(int64) |  |  |
| `rateBp` | integer(int32) |  |  |
| `amount` | integer(int64) |  |  |
| `ruleVersion` | string |  |  |
| `sumCheck` | integer(int32) |  |  |
| `status` | string |  |  |
| `confirmedBy` | string |  |  |
| `confirmedAt` | string(date-time) |  |  |

### `PromoterRelationView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `relationNo` | string |  |  |
| `promoterNo` | string |  |  |
| `mchNo` | string |  |  |
| `boundAt` | string(date-time) |  |  |
| `status` | string |  |  |

### `PromoterView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `promoterNo` | string |  |  |
| `spNo` | string |  |  |
| `name` | string |  |  |
| `inviteCode` | string |  |  |
| `status` | string |  |  |
| `joinedAt` | string(date-time) |  |  |
| `boundMchCount` | integer(int64) |  |  |

### `ReconBatchPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `batchNo` | string |  |  |
| `channelCode` | string |  |  |
| `settleDate` | string(date) |  |  |
| `roundNo` | integer(int32) |  |  |
| `fileRef` | string |  |  |
| `fileRows` | integer(int32) |  |  |
| `fileAmount` | integer(int64) |  |  |
| `platformCnt` | integer(int32) |  |  |
| `platformAmount` | integer(int64) |  |  |
| `matchedCnt` | integer(int32) |  |  |
| `diffCnt` | integer(int32) |  |  |
| `platformOnlyCnt` | integer(int32) |  |  |
| `channelOnlyCnt` | integer(int32) |  |  |
| `status` | string |  |  |
| `startedAt` | string(date-time) |  |  |
| `finishedAt` | string(date-time) |  |  |
| `operator` | string |  |  |

### `ReconcileRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `batchNo` | string |  |  |
| `platform` | array<ref:LineRequest> |  |  |
| `channel` | array<ref:LineRequest> |  |  |

### `ReconDiffPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `diffNo` | string |  |  |
| `tenantId` | string |  |  |
| `batchNo` | string |  |  |
| `roundNo` | integer(int32) |  |  |
| `diffType` | string |  |  |
| `payNo` | string |  |  |
| `channelTradeNo` | string |  |  |
| `platformAmount` | integer(int64) |  |  |
| `channelAmount` | integer(int64) |  |  |
| `delta` | integer(int64) |  |  |
| `owner` | string |  |  |
| `deadlineAt` | string(date-time) |  |  |
| `action` | string |  |  |
| `reasonCode` | string |  |  |
| `poolType` | string |  |  |
| `status` | string |  |  |
| `resolution` | string |  |  |
| `evidenceRef` | string |  |  |
| `handler` | string |  |  |
| `closedAt` | string(date-time) |  |  |
| `autoIgnored` | integer(int32) |  |  |
| `ignoreReasonCode` | string |  |  |
| `handledAt` | string(date-time) |  |  |

### `ReconFilePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `fileNo` | string |  |  |
| `channelCode` | string |  |  |
| `settleDate` | string(date) |  |  |
| `fileName` | string |  |  |
| `fileHash` | string |  |  |
| `fileRows` | integer(int32) |  |  |
| `fileAmount` | integer(int64) |  |  |
| `sourceUrl` | string |  |  |
| `fetchAt` | string(date-time) |  |  |
| `status` | string |  |  |
| `errorMsg` | string |  |  |

### `RecoverRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `reason` | string |  |  |

### `RefundActionRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `refundNo` | string |  |  |

### `RefundApplyRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `payNo` | string |  |  |
| `outRefundNo` | string |  |  |
| `amount` | integer(int64) |  |  |
| `reasonCode` | string |  |  |
| `channelCode` | string |  |  |

### `RefundView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `refundNo` | string |  |  |
| `outRefundNo` | string |  |  |
| `payNo` | string |  |  |
| `amount` | integer(int64) |  |  |
| `refundableBefore` | integer(int64) |  |  |
| `refundableAfter` | integer(int64) |  |  |
| `status` | string |  |  |
| `channelRefundNo` | string |  |  |

### `RegisterCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `holdNo` | string |  |  |
| `requester` | string |  |  |
| `docRef` | string |  |  |
| `scope` | string |  |  |

### `ReleaseRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `holdNo` | string |  |  |
| `approver` | string |  |  |

### `RemoveListRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `listNo` | string |  |  |

### `RerunRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `jobNo` | string |  |  |
| `approver` | string |  |  |
| `reason` | string |  |  |

### `ResendRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `messageNo` | string |  |  |

### `ReserveRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sourceNo` | string |  |  |
| `limitFen` | integer(int64) |  |  |
| `amountFen` | integer(int64) |  |  |
| `ttlSeconds` | integer(int64) |  |  |

### `ResultAbnormalOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:AbnormalOrderPO |  |  |
| `traceId` | string |  |  |

### `ResultAgentView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:AgentView |  |  |
| `traceId` | string |  |  |

### `ResultAlertRecordPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:AlertRecordPO |  |  |
| `traceId` | string |  |  |

### `ResultAnnouncementPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:AnnouncementPO |  |  |
| `traceId` | string |  |  |

### `ResultApplyView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:ApplyView |  |  |
| `traceId` | string |  |  |

### `ResultApprovalOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:ApprovalOrderPO |  |  |
| `traceId` | string |  |  |

### `ResultAppView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:AppView |  |  |
| `traceId` | string |  |  |

### `ResultBatchView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:BatchView |  |  |
| `traceId` | string |  |  |

### `ResultBoolean`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | boolean |  |  |
| `traceId` | string |  |  |

### `ResultChannelView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:ChannelView |  |  |
| `traceId` | string |  |  |

### `ResultDirectMchView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:DirectMchView |  |  |
| `traceId` | string |  |  |

### `ResultDispositionRecordPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:DispositionRecordPO |  |  |
| `traceId` | string |  |  |

### `ResultEvidencePackagePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:EvidencePackagePO |  |  |
| `traceId` | string |  |  |

### `ResultExportTaskPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:ExportTaskPO |  |  |
| `traceId` | string |  |  |

### `ResultHomeVo`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:HomeVo |  |  |
| `traceId` | string |  |  |

### `ResultInteger`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | integer(int32) |  |  |
| `traceId` | string |  |  |

### `ResultInvoicePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:InvoicePO |  |  |
| `traceId` | string |  |  |

### `ResultJobRecordPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:JobRecordPO |  |  |
| `traceId` | string |  |  |

### `ResultJudicialAssistPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:JudicialAssistPO |  |  |
| `traceId` | string |  |  |

### `ResultLegalHoldPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:LegalHoldPO |  |  |
| `traceId` | string |  |  |

### `ResultLevelState`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:LevelState |  |  |
| `traceId` | string |  |  |

### `ResultListAccountBalancePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:AccountBalancePO> |  |  |
| `traceId` | string |  |  |

### `ResultListAccountFlowPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:AccountFlowPO> |  |  |
| `traceId` | string |  |  |

### `ResultListAlertRecordPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:AlertRecordPO> |  |  |
| `traceId` | string |  |  |

### `ResultListAmlReportPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:AmlReportPO> |  |  |
| `traceId` | string |  |  |

### `ResultListAnnouncementPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:AnnouncementPO> |  |  |
| `traceId` | string |  |  |

### `ResultListApplyView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:ApplyView> |  |  |
| `traceId` | string |  |  |

### `ResultListApprovalOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:ApprovalOrderPO> |  |  |
| `traceId` | string |  |  |

### `ResultListAppView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:AppView> |  |  |
| `traceId` | string |  |  |

### `ResultListBatchView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:BatchView> |  |  |
| `traceId` | string |  |  |

### `ResultListCategoryPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:CategoryPO> |  |  |
| `traceId` | string |  |  |

### `ResultListChannelCapabilityPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:ChannelCapabilityPO> |  |  |
| `traceId` | string |  |  |

### `ResultListChannelMaintainWindowPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:ChannelMaintainWindowPO> |  |  |
| `traceId` | string |  |  |

### `ResultListChannelStatusMapPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:ChannelStatusMapPO> |  |  |
| `traceId` | string |  |  |

### `ResultListChannelView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:ChannelView> |  |  |
| `traceId` | string |  |  |

### `ResultListConfigItemPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:ConfigItemPO> |  |  |
| `traceId` | string |  |  |

### `ResultListCostVersionPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:CostVersionPO> |  |  |
| `traceId` | string |  |  |

### `ResultListDefinition`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:Definition> |  |  |
| `traceId` | string |  |  |

### `ResultListDegradeSwitchPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:DegradeSwitchPO> |  |  |
| `traceId` | string |  |  |

### `ResultListDispositionRecordPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:DispositionRecordPO> |  |  |
| `traceId` | string |  |  |

### `ResultListEvidencePackagePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:EvidencePackagePO> |  |  |
| `traceId` | string |  |  |

### `ResultListInvoicePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:InvoicePO> |  |  |
| `traceId` | string |  |  |

### `ResultListJudicialAssistPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:JudicialAssistPO> |  |  |
| `traceId` | string |  |  |

### `ResultListLegalHoldPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:LegalHoldPO> |  |  |
| `traceId` | string |  |  |

### `ResultListMapStringObject`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<map> |  |  |
| `traceId` | string |  |  |

### `ResultListMchView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:MchView> |  |  |
| `traceId` | string |  |  |

### `ResultListObject`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<object> |  |  |
| `traceId` | string |  |  |

### `ResultListOptionView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:OptionView> |  |  |
| `traceId` | string |  |  |

### `ResultListOutboxMessagePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:OutboxMessagePO> |  |  |
| `traceId` | string |  |  |

### `ResultListParseResult`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:ParseResult> |  |  |
| `traceId` | string |  |  |

### `ResultListPayoutOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:PayoutOrderPO> |  |  |
| `traceId` | string |  |  |

### `ResultListProfitOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:ProfitOrderPO> |  |  |
| `traceId` | string |  |  |

### `ResultListReconBatchPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:ReconBatchPO> |  |  |
| `traceId` | string |  |  |

### `ResultListReconDiffPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:ReconDiffPO> |  |  |
| `traceId` | string |  |  |

### `ResultListReconFilePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:ReconFilePO> |  |  |
| `traceId` | string |  |  |

### `ResultListRefundView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:RefundView> |  |  |
| `traceId` | string |  |  |

### `ResultListRiskInspectionPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:RiskInspectionPO> |  |  |
| `traceId` | string |  |  |

### `ResultListRiskLevelPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:RiskLevelPO> |  |  |
| `traceId` | string |  |  |

### `ResultListRiskListPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:RiskListPO> |  |  |
| `traceId` | string |  |  |

### `ResultListRiskRulePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:RiskRulePO> |  |  |
| `traceId` | string |  |  |

### `ResultListRouteRulePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:RouteRulePO> |  |  |
| `traceId` | string |  |  |

### `ResultListRouteWeightPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:RouteWeightPO> |  |  |
| `traceId` | string |  |  |

### `ResultListRuleOption`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:RuleOption> |  |  |
| `traceId` | string |  |  |

### `ResultListSaasEntitlementPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:SaasEntitlementPO> |  |  |
| `traceId` | string |  |  |

### `ResultListSaasPlanPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:SaasPlanPO> |  |  |
| `traceId` | string |  |  |

### `ResultListSettleOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:SettleOrderPO> |  |  |
| `traceId` | string |  |  |

### `ResultListSourceAppidPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:SourceAppidPO> |  |  |
| `traceId` | string |  |  |

### `ResultListSourceHealthPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:SourceHealthPO> |  |  |
| `traceId` | string |  |  |

### `ResultListSourceScenePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:SourceScenePO> |  |  |
| `traceId` | string |  |  |

### `ResultListSourceView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:SourceView> |  |  |
| `traceId` | string |  |  |

### `ResultListSplitOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:SplitOrderPO> |  |  |
| `traceId` | string |  |  |

### `ResultListString`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<string> |  |  |
| `traceId` | string |  |  |

### `ResultListTicketPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:TicketPO> |  |  |
| `traceId` | string |  |  |

### `ResultListVoucherPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | array<ref:VoucherPO> |  |  |
| `traceId` | string |  |  |

### `ResultLoginResponse`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:LoginResponse |  |  |
| `traceId` | string |  |  |

### `ResultMapStringObject`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | map |  |  |
| `traceId` | string |  |  |

### `ResultMapStringString`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | map |  |  |
| `traceId` | string |  |  |

### `ResultMchChangeView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:MchChangeView |  |  |
| `traceId` | string |  |  |

### `ResultMchView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:MchView |  |  |
| `traceId` | string |  |  |

### `ResultObject`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | object |  |  |
| `traceId` | string |  |  |

### `ResultOrderView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:OrderView |  |  |
| `traceId` | string |  |  |

### `ResultPageResultAbnormalOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PageResultAbnormalOrderPO |  |  |
| `traceId` | string |  |  |

### `ResultPageResultAgentView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PageResultAgentView |  |  |
| `traceId` | string |  |  |

### `ResultPageResultAnnouncementPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PageResultAnnouncementPO |  |  |
| `traceId` | string |  |  |

### `ResultPageResultAppView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PageResultAppView |  |  |
| `traceId` | string |  |  |

### `ResultPageResultDirectMchView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PageResultDirectMchView |  |  |
| `traceId` | string |  |  |

### `ResultPageResultMapStringObject`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PageResultMapStringObject |  |  |
| `traceId` | string |  |  |

### `ResultPageResultMchView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PageResultMchView |  |  |
| `traceId` | string |  |  |

### `ResultPageResultOrderView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PageResultOrderView |  |  |
| `traceId` | string |  |  |

### `ResultPageResultPromoterRelationView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PageResultPromoterRelationView |  |  |
| `traceId` | string |  |  |

### `ResultPageResultPromoterView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PageResultPromoterView |  |  |
| `traceId` | string |  |  |

### `ResultPageResultSaasBillPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PageResultSaasBillPO |  |  |
| `traceId` | string |  |  |

### `ResultPageResultSpView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PageResultSpView |  |  |
| `traceId` | string |  |  |

### `ResultPageResultTenantLifecyclePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PageResultTenantLifecyclePO |  |  |
| `traceId` | string |  |  |

### `ResultPageResultTradeOrderVo`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PageResultTradeOrderVo |  |  |
| `traceId` | string |  |  |

### `ResultParamView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:ParamView |  |  |
| `traceId` | string |  |  |

### `ResultPartnerRouteDecisionVo`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PartnerRouteDecisionVo |  |  |
| `traceId` | string |  |  |

### `ResultPayoutOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PayoutOrderPO |  |  |
| `traceId` | string |  |  |

### `ResultPostResult`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PostResult |  |  |
| `traceId` | string |  |  |

### `ResultProfileSubmitView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:ProfileSubmitView |  |  |
| `traceId` | string |  |  |

### `ResultProfitBillPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:ProfitBillPO |  |  |
| `traceId` | string |  |  |

### `ResultProfitOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:ProfitOrderPO |  |  |
| `traceId` | string |  |  |

### `ResultPromoterView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:PromoterView |  |  |
| `traceId` | string |  |  |

### `ResultReconBatchPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:ReconBatchPO |  |  |
| `traceId` | string |  |  |

### `ResultRefundView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:RefundView |  |  |
| `traceId` | string |  |  |

### `ResultRiskDecision`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:RiskDecision |  |  |
| `traceId` | string |  |  |

### `ResultRiskInspectionPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:RiskInspectionPO |  |  |
| `traceId` | string |  |  |

### `ResultRiskListPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:RiskListPO |  |  |
| `traceId` | string |  |  |

### `ResultRiskRulePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:RiskRulePO |  |  |
| `traceId` | string |  |  |

### `ResultRouteDecision`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:RouteDecision |  |  |
| `traceId` | string |  |  |

### `ResultRouteRulePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:RouteRulePO |  |  |
| `traceId` | string |  |  |

### `ResultSaasBillAdjustPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:SaasBillAdjustPO |  |  |
| `traceId` | string |  |  |

### `ResultSaasBillPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:SaasBillPO |  |  |
| `traceId` | string |  |  |

### `ResultSaasPlanPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:SaasPlanPO |  |  |
| `traceId` | string |  |  |

### `ResultSaasSubscriptionPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:SaasSubscriptionPO |  |  |
| `traceId` | string |  |  |

### `ResultSaasUsagePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:SaasUsagePO |  |  |
| `traceId` | string |  |  |

### `ResultSecretView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:SecretView |  |  |
| `traceId` | string |  |  |

### `ResultSettleOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:SettleOrderPO |  |  |
| `traceId` | string |  |  |

### `ResultSourceCapacityPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:SourceCapacityPO |  |  |
| `traceId` | string |  |  |

### `ResultSourceView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:SourceView |  |  |
| `traceId` | string |  |  |

### `ResultSpView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:SpView |  |  |
| `traceId` | string |  |  |

### `ResultSubmitResult`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:SubmitResult |  |  |
| `traceId` | string |  |  |

### `ResultTenantLifecyclePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:TenantLifecyclePO |  |  |
| `traceId` | string |  |  |

### `ResultTicketMessageVo`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:TicketMessageVo |  |  |
| `traceId` | string |  |  |

### `ResultTicketPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:TicketPO |  |  |
| `traceId` | string |  |  |

### `ResultTradeOrderVo`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | ref:TradeOrderVo |  |  |
| `traceId` | string |  |  |

### `ResultVoid`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `code` | string |  |  |
| `message` | string |  |  |
| `requestId` | string |  |  |
| `data` | object |  |  |
| `traceId` | string |  |  |

### `ReviewRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenant_id` | string |  |  |
| `no` | string |  |  |
| `status` | string |  |  |

### `RiskDecision`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `decision` | string |  |  |
| `hits` | array<ref:Hit> |  |  |
| `reason` | string |  |  |

### `RiskInspectionPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `inspectNo` | string |  |  |
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `inspectType` | string |  |  |
| `triggerRef` | string |  |  |
| `result` | string |  |  |
| `findings` | string |  |  |
| `inspector` | string |  |  |
| `inspectedAt` | string(date-time) |  |  |
| `nextAt` | string(date-time) |  |  |

### `RiskLevelPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `levelNo` | string |  |  |
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `level` | string |  |  |
| `changedFrom` | string |  |  |
| `score` | integer(int32) |  |  |
| `basis` | string |  |  |
| `operator` | string |  |  |
| `changedAt` | string(date-time) |  |  |

### `RiskListPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `listNo` | string |  |  |
| `listType` | string |  |  |
| `objectType` | string |  |  |
| `objectHash` | string |  |  |
| `objectMask` | string |  |  |
| `scope` | string |  |  |
| `tenantId` | string |  |  |
| `source` | string |  |  |
| `effectiveFrom` | string(date-time) |  |  |
| `expireAt` | string(date-time) |  |  |
| `status` | string |  |  |

### `RiskPolicy`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `settlementDays` | integer(int32) |  |  |
| `inspectionMonths` | integer(int32) |  |  |
| `allowNewReceiver` | boolean |  |  |
| `dualReview` | boolean |  |  |
| `largeAmountReview` | boolean |  |  |

### `RiskRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `payNo` | string |  |  |
| `scene` | string |  |  |
| `amountFen` | integer(int64) |  |  |
| `region` | string |  |  |
| `ipHash` | string |  |  |
| `deviceHash` | string |  |  |
| `occurAt` | string(date-time) |  |  |
| `recentCount` | integer(int32) |  |  |

### `RiskRulePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `ruleNo` | string |  |  |
| `ruleVersion` | string |  |  |
| `ruleType` | string |  |  |
| `dimension` | string |  |  |
| `conditionJson` | string |  |  |
| `action` | string |  |  |
| `priority` | integer(int32) |  |  |
| `effectiveFrom` | string(date-time) |  |  |
| `status` | string |  |  |

### `RollbackRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `ruleNo` | string |  |  |
| `targetVersion` | string |  |  |

### `RouteCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `channelCode` | string |  |  |
| `scene` | string |  |  |
| `categoryCode` | string |  |  |
| `amountFen` | integer(int64) |  |  |
| `requestKey` | string |  |  |

### `RouteDecision`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `ok` | boolean |  |  |
| `selectedSource` | string |  |  |
| `selectedChannelCode` | string |  |  |
| `noRouteReason` | string |  |  |
| `candidates` | array<ref:Candidate> |  |  |
| `eliminated` | array<ref:Elimination> |  |  |
| `totalWeight` | integer(int64) |  |  |
| `elapsedMs` | integer(int64) |  |  |

### `RouteDegradeRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `switchCode` | string |  |  |
| `scopeType` | string |  |  |
| `scopeValue` | string |  |  |
| `level` | string |  |  |
| `reason` | string |  |  |
| `triggeredBy` | string |  |  |
| `autoRecover` | integer(int32) |  |  |

### `RouteRulePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `ruleNo` | string |  |  |
| `ruleName` | string |  |  |
| `priority` | integer(int32) |  |  |
| `sceneCode` | string |  |  |
| `categoryCode` | string |  |  |
| `amountMin` | integer(int64) |  |  |
| `amountMax` | integer(int64) |  |  |
| `regionCode` | string |  |  |
| `targetJson` | string |  |  |
| `version` | string |  |  |
| `effectiveFrom` | string(date-time) |  |  |
| `status` | string |  |  |

### `RouteRuleRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `ruleNo` | string |  |  |
| `ruleName` | string |  |  |
| `priority` | integer(int32) |  |  |
| `sceneCode` | string |  |  |
| `categoryCode` | string |  |  |
| `amountMin` | integer(int64) |  |  |
| `amountMax` | integer(int64) |  |  |
| `regionCode` | string |  |  |
| `targetJson` | string |  |  |
| `version` | string |  |  |
| `effectiveFrom` | string(date-time) |  |  |
| `status` | string |  |  |

### `RouteWeightPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `sourceNo` | string |  |  |
| `weight` | integer(int32) |  |  |
| `version` | string |  |  |
| `effectiveFrom` | string(date-time) |  |  |
| `status` | string |  |  |

### `RouteWeightRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `sourceNo` | string |  |  |
| `weight` | integer(int32) |  |  |
| `version` | string |  |  |
| `effectiveFrom` | string(date-time) |  |  |
| `status` | string |  |  |

### `RuleDraft`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `ruleNo` | string |  |  |
| `ruleType` | string |  |  |
| `dimension` | string |  |  |
| `conditionJson` | string |  |  |
| `action` | string |  |  |
| `priority` | integer(int32) |  |  |
| `effectiveFrom` | string(date-time) |  |  |

### `RuleOption`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `ruleNo` | string |  |  |
| `ruleName` | string |  |  |
| `status` | string |  |  |
| `version` | string |  |  |

### `RuleStatusRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `ruleNo` | string |  |  |
| `status` | string |  |  |

### `SaasBillActionRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `billNo` | string |  |  |
| `reason` | string |  |  |

### `SaasBillAdjustPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `adjustNo` | string |  |  |
| `tenantId` | string |  |  |
| `billNo` | string |  |  |
| `amount` | integer(int64) |  |  |
| `reason` | string |  |  |
| `status` | string |  |  |

### `SaasBillPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `billNo` | string |  |  |
| `tenantId` | string |  |  |
| `period` | string |  |  |
| `planNo` | string |  |  |
| `amount` | integer(int64) |  |  |
| `discount` | integer(int64) |  |  |
| `payable` | integer(int64) |  |  |
| `status` | string |  |  |
| `dueAt` | string(date-time) |  |  |
| `paidAt` | string(date-time) |  |  |

### `SaasBillRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `period` | string |  |  |
| `planNo` | string |  |  |
| `amount` | integer(int64) |  |  |
| `discount` | integer(int64) |  |  |
| `dueAt` | string(date-time) |  |  |

### `SaasDisputeRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `billNo` | string |  |  |
| `amount` | integer(int64) |  |  |
| `reason` | string |  |  |

### `SaasEntitlementPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `entitlementNo` | string |  |  |
| `tenantId` | string |  |  |
| `capabilityCode` | string |  |  |
| `scopeType` | string |  |  |
| `scopeId` | string |  |  |
| `enabled` | integer(int32) |  |  |
| `quotaLimit` | integer(int64) |  |  |
| `quotaUsed` | integer(int64) |  |  |
| `quotaPeriod` | string |  |  |
| `planNo` | string |  |  |
| `source` | string |  |  |
| `effectiveFrom` | string(date-time) |  |  |
| `effectiveTo` | string(date-time) |  |  |
| `suspendLevel` | string |  |  |
| `remark` | string |  |  |

### `SaasPlanPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `planNo` | string |  |  |
| `planName` | string |  |  |
| `tier` | string |  |  |
| `quotaTxn` | integer(int32) |  |  |
| `quotaMch` | integer(int32) |  |  |
| `quotaSource` | integer(int32) |  |  |
| `featureJson` | string |  |  |
| `slaLevel` | string |  |  |
| `supportLevel` | string |  |  |
| `price` | integer(int64) |  |  |
| `status` | string |  |  |

### `SaasPlanRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `planNo` | string |  |  |
| `planName` | string |  |  |
| `tier` | string |  |  |
| `quotaTxn` | integer(int32) |  |  |
| `quotaMch` | integer(int32) |  |  |
| `quotaSource` | integer(int32) |  |  |
| `featureJson` | string |  |  |
| `slaLevel` | string |  |  |
| `supportLevel` | string |  |  |
| `price` | integer(int64) |  |  |
| `status` | string |  |  |

### `SaasSubscribeRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `planNo` | string |  |  |
| `endAt` | string(date-time) |  |  |

### `SaasSubscriptionPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `subNo` | string |  |  |
| `tenantId` | string |  |  |
| `planNo` | string |  |  |
| `startAt` | string(date-time) |  |  |
| `endAt` | string(date-time) |  |  |
| `changeType` | string |  |  |
| `effectiveAt` | string(date-time) |  |  |
| `status` | string |  |  |

### `SaasUsagePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `usageNo` | string |  |  |
| `tenantId` | string |  |  |
| `period` | string |  |  |
| `metric` | string |  |  |
| `qty` | integer(int64) |  |  |
| `billableQty` | integer(int64) |  |  |
| `ruleVersion` | string |  |  |
| `traceRef` | string |  |  |

### `SaasUsageRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `period` | string |  |  |
| `metric` | string |  |  |
| `qty` | integer(int64) |  |  |
| `billableQty` | integer(int64) |  |  |
| `ruleVersion` | string |  |  |

### `SceneCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `sourceNo` | string |  |  |
| `ownerTenantId` | string |  |  |
| `sceneCode` | string |  |  |
| `opened` | integer(int32) |  |  |
| `receiptNo` | string |  |  |
| `expireAt` | string(date-time) |  |  |

### `SecretView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `appId` | string |  |  |
| `secretId` | string |  |  |
| `secretTail` | string |  |  |

### `SettleCalculateRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `period` | string |  |  |
| `cycle` | string |  |  |
| `gross` | integer(int64) |  |  |
| `fee` | integer(int64) |  |  |
| `refundAmt` | integer(int64) |  |  |
| `splitAmt` | integer(int64) |  |  |
| `penaltyAndArrears` | integer(int64) |  |  |
| `mchNo` | string |  |  |
| `channelCode` | string |  |  |

### `SettleConfirmRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `settleNo` | string |  |  |

### `SettleExportRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `status` | string |  |  |
| `period` | string |  |  |

### `SettleOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `settleNo` | string |  |  |
| `tenantId` | string |  |  |
| `period` | string |  |  |
| `cycle` | string |  |  |
| `gross` | integer(int64) |  |  |
| `fee` | integer(int64) |  |  |
| `refundAmt` | integer(int64) |  |  |
| `adjustAmt` | integer(int64) |  |  |
| `net` | integer(int64) |  |  |
| `splitAmount` | integer(int64) |  |  |
| `penaltyAndArrears` | integer(int64) |  |  |
| `disputeFrozen` | integer(int64) |  |  |
| `arrearsDeduction` | integer(int64) |  |  |
| `status` | string |  |  |
| `calcAt` | string(date-time) |  |  |
| `confirmedBy` | string |  |  |
| `paidAt` | string(date-time) |  |  |

### `SignVerifyRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `timestamp` | string |  |  |
| `nonce` | string |  |  |
| `method` | string |  |  |
| `path` | string |  |  |
| `body` | string |  |  |
| `signature` | string |  |  |

### `SmsLoginRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantCode` | string |  |  |
| `mobile` | string |  |  |
| `code` | string |  |  |
| `entry` | enum(MGMT, PARTNER, MCH, DM, CASHIER) |  |  |

### `SmsSendRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantCode` | string |  |  |
| `mobile` | string |  |  |
| `scene` | string |  |  |
| `entry` | enum(MGMT, PARTNER, MCH, DM, CASHIER) |  |  |

### `SourceAppidPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `sourceNo` | string |  |  |
| `ownerTenantId` | string |  |  |
| `spAppid` | string |  |  |
| `subAppid` | string |  |  |
| `bindStatus` | string |  |  |
| `boundAt` | string(date-time) |  |  |

### `SourceCapacityPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `sourceNo` | string |  |  |
| `ownerTenantId` | string |  |  |
| `singleLimit` | integer(int64) |  |  |
| `dailyLimit` | integer(int64) |  |  |
| `monthlyLimit` | integer(int64) |  |  |
| `tpsLimit` | integer(int32) |  |  |
| `warnThreshold` | integer(int32) |  |  |
| `tempLimit` | integer(int64) |  |  |
| `tempExpireAt` | string(date-time) |  |  |
| `usedToday` | integer(int64) |  |  |
| `usedMonth` | integer(int64) |  |  |

### `SourceHealthPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `sourceNo` | string |  |  |
| `ownerTenantId` | string |  |  |
| `statDate` | string(date) |  |  |
| `sampleCnt` | integer(int32) |  |  |
| `successRate` | number |  |  |
| `avgCostMs` | integer(int32) |  |  |
| `failTop5Json` | string |  |  |
| `unknownRatio` | number |  |  |
| `quotaWarn` | integer(int32) |  |  |

### `SourceScenePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `sourceNo` | string |  |  |
| `ownerTenantId` | string |  |  |
| `sceneCode` | string |  |  |
| `opened` | integer(int32) |  |  |
| `receiptNo` | string |  |  |
| `openedAt` | string(date-time) |  |  |
| `expireAt` | string(date-time) |  |  |

### `SourceStatusRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sourceNo` | string |  |  |
| `status` | string |  |  |

### `SourceView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `sourceNo` | string |  |  |
| `channelCode` | string |  |  |
| `sourceName` | string |  |  |
| `ownerTenantId` | string |  |  |
| `status` | string |  |  |
| `remainQuota` | integer(int64) |  |  |
| `healthScore` | integer(int32) |  |  |

### `SplitApplyRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `payNo` | string |  |  |
| `outSplitNo` | string |  |  |
| `shares` | array<ref:SplitShareRequest> |  |  |

### `SplitOrderPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `splitNo` | string |  |  |
| `outSplitNo` | string |  |  |
| `payNo` | string |  |  |
| `tenantId` | string |  |  |
| `receiverNo` | string |  |  |
| `amount` | integer(int64) |  |  |
| `ratioBp` | integer(int32) |  |  |
| `capSnapshot` | integer(int64) |  |  |
| `status` | string |  |  |
| `channelSplitNo` | string |  |  |
| `reversedRef` | string |  |  |
| `appliedAt` | string(date-time) |  |  |
| `finishedAt` | string(date-time) |  |  |

### `SplitShareRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `receiverNo` | string |  |  |
| `amountFen` | integer(int64) |  |  |
| `ratioBp` | integer(int32) |  |  |

### `SpProfileUpdate`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `spName` | string |  |  |
| `legalPerson` | string |  |  |
| `contactMobileMask` | string |  |  |

### `SpView`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `spNo` | string |  |  |
| `tenantId` | string |  |  |
| `spName` | string |  |  |
| `status` | string |  |  |
| `agentLevel` | integer(int32) |  |  |
| `parentSpNo` | string |  |  |
| `guaranteeAmount` | integer(int64) |  |  |
| `contactMobileMask` | string |  |  |

### `StaffCreateRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `loginName` | string |  |  |
| `roleCode` | string |  |  |

### `StaffRoleRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `userNo` | string |  |  |
| `roleCode` | string |  |  |

### `StaffStatusRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `userNo` | string |  |  |
| `status` | string |  |  |

### `StartBatchRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `channelCode` | string |  |  |
| `settleDate` | string(date) |  |  |
| `roundNo` | integer(int32) |  |  |
| `fileRef` | string |  |  |

### `StartRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `jobCode` | string |  |  |
| `shardNo` | integer(int32) |  |  |

### `StatusMapCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `channelCode` | string |  |  |
| `rawCode` | string |  |  |
| `platformStatus` | string |  |  |
| `retryable` | integer(int32) |  |  |
| `mappedVersion` | string |  |  |
| `reason` | string |  |  |
| `effectiveFrom` | string(date-time) |  |  |

### `StatusRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `status` | string |  |  |

### `StepRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `applyNo` | string |  |  |
| `targetStep` | string |  |  |

### `SubmitCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `reportNo` | string |  |  |
| `tenantId` | string |  |  |
| `mchNo` | string |  |  |
| `reportType` | string |  |  |
| `amountFen` | integer(int64) |  |  |
| `txRefs` | string |  |  |
| `receiver` | string |  |  |
| `submittedAt` | string(date-time) |  |  |

### `SubmitResult`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `report` | ref:AmlReportPO |  |  |
| `created` | boolean |  |  |

### `TenantCloseRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenant_id` | string |  |  |
| `approval_no` | string |  |  |

### `TenantExportRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `status` | string |  |  |

### `TenantLifecyclePO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `lifecycleNo` | string |  |  |
| `tenantId` | string |  |  |
| `tenantType` | string |  |  |
| `status` | string |  |  |
| `trialStartAt` | string(date-time) |  |  |
| `trialEndAt` | string(date-time) |  |  |
| `activatedAt` | string(date-time) |  |  |
| `arrearsSince` | string(date-time) |  |  |
| `frozenAt` | string(date-time) |  |  |
| `closedAt` | string(date-time) |  |  |
| `purgeDueAt` | string(date-time) |  |  |
| `closeReason` | string |  |  |
| `onboardChannel` | string |  |  |
| `ownerStaff` | string |  |  |
| `planNo` | string |  |  |
| `version` | integer(int32) |  |  |
| `remark` | string |  |  |

### `TenantStatusRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `targetStatus` | string |  |  |

### `TicketCreateRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `ticketType` | string |  |  |
| `priority` | string |  |  |
| `subject` | string |  |  |

### `TicketMessageVo`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `messageNo` | string |  |  |
| `ticketNo` | string |  |  |
| `tenantId` | string |  |  |
| `senderType` | string |  |  |
| `senderId` | string |  |  |
| `content` | string |  |  |
| `createdAt` | string(date-time) |  |  |

### `TicketPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `ticketNo` | string |  |  |
| `ticketType` | string |  |  |
| `tenantId` | string |  |  |
| `priority` | string |  |  |
| `source` | string |  |  |
| `subject` | string |  |  |
| `status` | string |  |  |
| `assignee` | string |  |  |
| `firstRespAt` | string(date-time) |  |  |
| `resolvedAt` | string(date-time) |  |  |
| `slaOk` | integer(int32) |  |  |
| `firstRespDeadline` | string(date-time) |  |  |

### `TicketReplyRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `ticketNo` | string |  |  |
| `content` | string |  |  |

### `TradeExportRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string |  |  |
| `status` | string |  |  |
| `mchNo` | string |  |  |
| `payNo` | string |  |  |

### `TradeOrderVo`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `payNo` | string |  |  |
| `outTradeNo` | string |  |  |
| `mchNo` | string |  |  |
| `appId` | string |  |  |
| `scene` | string |  |  |
| `amount` | integer(int64) |  |  |
| `fee` | integer(int64) |  |  |
| `paidAmount` | integer(int64) |  |  |
| `channelCode` | string |  |  |
| `sourceNo` | string |  |  |
| `status` | string |  |  |
| `channelStatus` | string |  |  |
| `expireAt` | string(date-time) |  |  |
| `paidAt` | string(date-time) |  |  |
| `createdAt` | string(date-time) |  |  |

### `UnbindRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |

### `UnifiedRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `appId` | string |  |  |
| `outTradeNo` | string |  |  |
| `channelCode` | string |  |  |
| `scene` | string |  |  |
| `subject` | string |  |  |
| `amount` | integer(int64) |  |  |
| `notifyUrl` | string |  |  |

### `ViewAsRequest`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `targetTenantId` | string |  |  |
| `action` | string |  |  |
| `password` | string |  |  |

### `VoucherPO`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `version` | integer(int32) |  |  |
| `createdAt` | string(date-time) |  |  |
| `updatedAt` | string(date-time) |  |  |
| `createdBy` | string |  |  |
| `updatedBy` | string |  |  |
| `traceId` | string |  |  |
| `voucherNo` | string |  |  |
| `tenantId` | string |  |  |
| `bizType` | string |  |  |
| `refNo` | string |  |  |
| `entryCnt` | integer(int32) |  |  |
| `debitTotal` | integer(int64) |  |  |
| `creditTotal` | integer(int64) |  |  |
| `balanced` | integer(int32) |  |  |
| `period` | string |  |  |
| `postedAt` | string(date-time) |  |  |

### `WindowCommand`

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | integer(int64) |  |  |
| `channelCode` | string |  |  |
| `windowStart` | string(date-time) |  |  |
| `windowEnd` | string(date-time) |  |  |
| `scopeJson` | string |  |  |
| `reason` | string |  |  |
| `status` | string |  |  |

