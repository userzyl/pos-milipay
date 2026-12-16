package com.pay.milipay.contracts.identity;

import java.util.List;
import java.util.Set;

/**
 * 按钮级权限码注册表（02/06 §4.1 + 01/08 页面矩阵）。
 * 命名：域.对象.动作；一个码只对应一个动作，发布后不可改语义。
 */
public final class PermissionCodes {

    public static final String TRADE_PAYMENT_CREATE = "trade.payment.create";
    public static final String TRADE_ORDER_READ = "trade.order.read";
    public static final String TRADE_REFUND_CREATE = "trade.refund.create";
    public static final String TRADE_REFUND_READ = "trade.refund.read";
    public static final String TRADE_REFUND_WRITE = "trade.refund.write";
    public static final String TRADE_ABNORMAL_WRITE = "trade.abnormal.write";
    public static final String FINANCE_SETTLEMENT_READ = "finance.settlement.read";
    public static final String FINANCE_SETTLEMENT_CONFIRM = "finance.settlement.confirm";
    /** F05：结算待归属分录（财务认领）。 */
    public static final String FINANCE_SETTLE_UNASSIGNEDREAD = "finance.settle.unassignedread";
    /** F09：结算账户申请 / 复核 / 查询（一码一接口）。 */
    public static final String SETTLE_ACCOUNT_READ = "settle.account.read";
    public static final String SETTLE_ACCOUNT_WRITE = "settle.account.write";
    public static final String SETTLE_ACCOUNT_REVIEW = "settle.account.review";
    public static final String FINANCE_PAYOUT_SUBMIT = "finance.payout.submit";
    public static final String FINANCE_PAYOUT_REVIEW = "finance.payout.review";
    public static final String FINANCE_ADJUST_CREATE = "finance.adjust.create";
    public static final String FINANCE_ADJUST_REVIEW = "finance.adjust.review";
    /** S08 / V108：对账中心调账建单与执行（与结算域 FIN-10 手工过账的 create 码分离）。 */
    public static final String FINANCE_ADJUST_WRITE = "finance.adjust.write";
    public static final String FINANCE_ADJUST_EXECUTE = "finance.adjust.execute";
    /** S08 / V108：争议建案/冻结/举证/裁定/查询。 */
    public static final String DISPUTE_CASE_WRITE = "dispute.case.write";
    public static final String DISPUTE_CASE_FREEZE = "dispute.case.freeze";
    public static final String DISPUTE_CASE_EVIDENCE = "dispute.case.evidence";
    public static final String DISPUTE_CASE_ADJUDICATE = "dispute.case.adjudicate";
    public static final String DISPUTE_CASE_READ = "dispute.case.read";
    /** M07 / V111：双人确认入口（F-02 fail-closed 启动校验要求管理端必须声明权限码）。 */
    public static final String GOVERN_DUALCONFIRM_INITIATE = "govern.dualconfirm.initiate";
    public static final String GOVERN_DUALCONFIRM_DECIDE = "govern.dualconfirm.decide";
    public static final String GOVERN_DUALCONFIRM_READ = "govern.dualconfirm.read";
    /** V112：一码一接口拆分（权限快照门禁 CODE_MULTI_OPERATION）。 */
    public static final String CHANNEL_MAPPING_PREVIEW = "channel.mapping.preview";
    public static final String MERCHANT_CHANNELMAPPING_STATUS = "merchant.channelmapping.status";
    public static final String MERCHANT_CHANNELMAPPING_EXPIRE = "merchant.channelmapping.expire";
    public static final String MERCHANT_CHANNELMAPPING_TOKEN = "merchant.channelmapping.token";
    public static final String MERCHANT_QUALIFICATION_EXPIRING = "merchant.qualification.expiring";
    public static final String FINANCE_PROFITBILL_LEGACYREAD = "finance.profitbill.legacyread";
    public static final String FINANCE_PROFITBILL_LEGACYREASSIGN = "finance.profitbill.legacyreassign";
    public static final String FINANCE_PROFITBILL_LEGACYVOID = "finance.profitbill.legacyvoid";
    public static final String FINANCE_RECON_DIFF_PREPARE = "finance.recon.diffprepare";
    public static final String FINANCE_PAYOUT_RECEIPT = "finance.payout.receipt";
    public static final String FINANCE_PAYOUT_RECEIPT_MATCH = "finance.payout.receiptmatch";
    public static final String FINANCE_PAYOUT_RETURNED = "finance.payout.returned";
    public static final String FINANCE_SPLITRECEIVER_AUTH = "finance.splitreceiver.auth";
    public static final String FINANCE_WITHDRAW_REVIEW = "finance.withdraw.review";
    public static final String FINANCE_WITHDRAW_SUBMIT = "finance.withdraw.submit";
    public static final String FINANCE_WITHDRAW_PAID = "finance.withdraw.paid";
    public static final String FINANCE_WITHDRAW_FAILED = "finance.withdraw.failed";
    public static final String DISPUTE_CASE_DETAIL = "dispute.case.detail";
    /** V113：F15 支付宝授权令牌一码一接口拆分。 */
    public static final String CHANNEL_AUTHTOKEN_READ = "channel.authtoken.read";
    public static final String CHANNEL_AUTHTOKEN_REQUEST = "channel.authtoken.request";
    public static final String CHANNEL_AUTHTOKEN_COMPLETE = "channel.authtoken.complete";
    public static final String CHANNEL_AUTHTOKEN_EXCHANGE = "channel.authtoken.exchange";
    public static final String CHANNEL_AUTHTOKEN_REFRESH = "channel.authtoken.refresh";
    public static final String CHANNEL_AUTHTOKEN_REVOKE = "channel.authtoken.revoke";
    public static final String FINANCE_PROFIT_READ = "finance.profit.read";
    /** §5.7：费率读取（不含成本构成）。 */
    public static final String RATE_READ = "rate.version.read";
    /** §5.7.3：费率试算（不落库，无副作用）。 */
    public static final String RATE_TRIAL = "rate.version.trial";
    /** §5.7.2：费率版本保存（生成 DRAFT）。 */
    public static final String RATE_WRITE = "rate.version.write";
    /** §5.7.3 第 3 步：费率审批。 */
    public static final String RATE_APPROVE = "rate.version.approve";
    /** §5.7.6：费率回滚（生成新版本）。 */
    public static final String RATE_ROLLBACK = "rate.version.rollback";
    /** §5.7.5：服务商自助调价。 */
    public static final String RATE_SELF_ADJUST = "rate.version.selfadjust";
    /** §5.7.4：分润规则读取。 */
    public static final String PROFIT_RULE_READ = "profit.rule.read";
    /** §5.7.4：分润规则保存。 */
    public static final String PROFIT_RULE_WRITE = "profit.rule.write";
    public static final String FINANCE_INVOICE_WRITE = "finance.invoice.write";
    /** F10：存量分润转余额改派/作废。 */
    public static final String FINANCE_PROFITBILL_LEGACYHANDLE = "finance.profitbill.legacyhandle";
    public static final String FINANCE_RECON_READ = "finance.recon.read";
    public static final String RISK_RULE_READ = "risk.rule.read";
    public static final String RISK_RULE_UPDATE = "risk.rule.update";
    public static final String RISK_LIST_READ = "risk.list.read";
    public static final String CHANNEL_SOURCE_READ = "channel.source.read";
    /** M01：号源就绪自检（缺权重/成本/凭证/能力位）。 */
    public static final String CHANNEL_SOURCE_READINESS = "channel.source.readiness";
    public static final String CHANNEL_ACCOUNT_ONLINE = "channel.account.online";
    public static final String CHANNEL_COST_READ = "channel.cost.read";
    public static final String MERCHANT_PROFILE_READ = "merchant.profile.read";
    public static final String MERCHANT_PROFILE_WRITE = "merchant.profile.write";
    public static final String MERCHANT_FEE_UPDATE = "merchant.fee.update";
    public static final String MERCHANT_APP_KEY_RESET = "merchant.app.key.reset";
    public static final String MERCHANT_APP_WRITE = "merchant.app.write";
    public static final String MERCHANT_STORE_WRITE = "merchant.store.write";
    public static final String MERCHANT_TERMINAL_WRITE = "merchant.terminal.write";
    public static final String MERCHANT_STAFF_WRITE = "merchant.staff.write";
    public static final String MERCHANT_AGENT_WRITE = "merchant.agent.write";
    public static final String ROUTE_DECISION_READ = "route.decision.read";
    public static final String ROUTE_RULE_WRITE = "route.rule.write";
    public static final String GOV_CONFIG_READ = "gov.config.read";
    public static final String GOV_APPROVAL_WRITE = "gov.approval.write";
    public static final String GOV_ACTAS_APPLY = "gov.actas.apply";
    public static final String GOV_ACTAS_APPROVE = "gov.actas.approve";
    public static final String GOV_AUDIT_EXPORT = "gov.audit.export";
    /** §15.6：日志中心统一检索（审计岗全平台，租户管理员仅自家）。 */
    public static final String GOV_AUDIT_READ = "gov.audit.read";
    public static final String SAAS_PLAN_READ = "saas.plan.read";
    public static final String SAAS_TENANT_READ = "saas.tenant.read";
    public static final String SAAS_BILL_READ = "saas.bill.read";
    public static final String SAAS_RENEWAL_READ = "saas.renewal.read";
    /** Q-17：两段码统一为三段码，与 06 §4.1 命名一致。 */
    public static final String TICKET_WRITE = "gov.ticket.write";
    public static final String SP_PROFILE_WRITE = "sp.profile.write";
    // 2026-12-05 P0-2 补齐：司法保全/取证/协查/处置逐接口权限码（原 11 个端点无码）
    public static final String RISK_HOLD_READ = "risk.hold.read";
    public static final String RISK_HOLD_WRITE = "risk.hold.write";
    public static final String RISK_HOLD_RELEASE = "risk.hold.release";
    public static final String RISK_EVIDENCE_READ = "risk.evidence.read";
    public static final String RISK_EVIDENCE_WRITE = "risk.evidence.write";
    public static final String RISK_JUDICIAL_READ = "risk.judicial.read";
    public static final String RISK_JUDICIAL_WRITE = "risk.judicial.write";
    public static final String RISK_JUDICIAL_EXECUTE = "risk.judicial.execute";
    public static final String RISK_DISPOSITION_READ = "risk.disposition.read";
    public static final String RISK_DISPOSITION_WRITE = "risk.disposition.write";
    // 2026-12-05 P1-11：核心服务执行入口权限码
    public static final String FINANCE_RECON_WRITE = "finance.recon.write";
    public static final String FINANCE_SETTLEMENT_WRITE = "finance.settlement.write";
    public static final String SAAS_BILL_WRITE = "saas.bill.write";

    // 2026-12-05 N-P2-6：一码一接口拆分（permission_granularity=split）
    public static final String CHANNEL_CHANNEL_READ = "channel.channel.read";
    public static final String CHANNEL_PARAM_READ = "channel.param.read";
    public static final String CHANNEL_CAPACITY_READ = "channel.capacity.read";
    public static final String CHANNEL_STATUSMAP_READ = "channel.statusmap.read";
    public static final String CHANNEL_MAINTENANCE_READ = "channel.maintenance.read";
    public static final String CHANNEL_SCENE_READ = "channel.scene.read";
    public static final String CHANNEL_HEALTH_READ = "channel.health.read";
    public static final String CHANNEL_APPID_READ = "channel.appid.read";
    public static final String CHANNEL_CATEGORY_READ = "channel.category.read";
    public static final String CHANNEL_CAPABILITY_READ = "channel.capability.read";
    public static final String CHANNEL_SCENE_WRITE = "channel.scene.write";
    public static final String CHANNEL_PARAM_WRITE = "channel.param.write";
    public static final String CHANNEL_APPID_WRITE = "channel.appid.write";
    public static final String CHANNEL_CATEGORY_WRITE = "channel.category.write";
    public static final String CHANNEL_CAPACITY_RESERVE = "channel.capacity.reserve";
    /** §4.12.2：号源凭证读取（只返回末 4 位/到期日，永不含明文）。 */
    public static final String CHANNEL_CREDENTIAL_READ = "channel.credential.read";
    /** §4.12.2：号源凭证新建 / 轮换 / 切流（资金合规动作，需审批单号）。 */
    public static final String CHANNEL_CREDENTIAL_WRITE = "channel.credential.write";
    public static final String MERCHANT_PROFILE_DETAIL = "merchant.profile.detail";
    /** P-D1：渠道子商户号映射查询 / 建档（服务商看名下、商户看自己）。 */
    public static final String MERCHANT_CHANNELMAPPING_READ = "merchant.channelmapping.read";
    public static final String MERCHANT_CHANNELMAPPING_WRITE = "merchant.channelmapping.write";
    /** P-D1：存量凭证 → 台账迁移（预览/执行，执行需双人）。 */
    public static final String CHANNEL_MAPPING_MIGRATE = "channel.mapping.migrate";
    /** F15 阶段 2：支付宝授权发起/刷新/失效（资金合规动作）。 */
    public static final String CHANNEL_AUTHTOKEN_WRITE = "channel.authtoken.write";
    public static final String MERCHANT_APPLYMENT_READ = "merchant.applyment.read";
    /** P-D3：向渠道提交进件（资金开户动作，需审批单号）。 */
    public static final String MERCHANT_APPLYMENT_SUBMIT = "merchant.applyment.submit";
    public static final String MERCHANT_ENTITY_READ = "merchant.entity.read";
    public static final String MERCHANT_ENTITY_TYPE_READ = "merchant.entitytype.read";
    public static final String SAAS_SUBSCRIPTION_WRITE = "saas.subscription.write";
    public static final String SAAS_USAGE_WRITE = "saas.usage.write";
    public static final String SAAS_BILL_ADJUST = "saas.bill.adjust";
    public static final String SAAS_BILL_PAID = "saas.bill.paid";
    public static final String SAAS_BILL_VOID = "saas.bill.void";
    public static final String FINANCE_RECON_RUN = "finance.recon.run";
    public static final String FINANCE_RECON_NEXT_ROUND = "finance.recon.nextround";
    public static final String FINANCE_RECON_AUTO_CLOSE = "finance.recon.autoclose";
    public static final String FINANCE_RECON_FILE_PARSE = "finance.recon.fileparse";
    // 2026-12-05 P2-14：页面列表/详情/下拉一码一 operation
    public static final String CHANNEL_CHANNEL_DETAIL = "channel.channel.detail";
    public static final String CHANNEL_CHANNEL_OPTIONS = "channel.channel.options";
    public static final String CHANNEL_SOURCE_DETAIL = "channel.source.detail";
    public static final String CHANNEL_SOURCE_OPTIONS = "channel.source.options";
    public static final String MERCHANT_PROFILE_PAGE = "merchant.profile.page";
    public static final String SP_PROFILE_READ = "sp.profile.read";
    public static final String SP_PROFILE_DETAIL = "sp.profile.detail";
    public static final String MERCHANT_DIRECT_READ = "merchant.direct.read";
    public static final String MERCHANT_DIRECT_DETAIL = "merchant.direct.detail";
    // 2026-12-05 P2-14 B2：OP 其余页面一码一 operation + 导出
    public static final String ROUTE_RULE_DETAIL = "route.rule.detail";
    public static final String ROUTE_RULE_OPTIONS = "route.rule.options";
    public static final String ROUTE_RULE_STATUS = "route.rule.status";
    public static final String TRADE_ORDER_PAGE = "trade.order.page";
    public static final String TRADE_ORDER_DETAIL = "trade.order.detail";
    public static final String TRADE_ORDER_CLOSE = "trade.order.close";
    public static final String TRADE_ABNORMAL_READ = "trade.abnormal.read";
    public static final String TRADE_ORDER_EXPORT = "trade.order.export";
    public static final String FINANCE_SETTLEMENT_DETAIL = "finance.settlement.detail";
    public static final String FINANCE_SETTLEMENT_EXPORT = "finance.settlement.export";
    public static final String RISK_RULE_DETAIL = "risk.rule.detail";
    public static final String RISK_RULE_OPTIONS = "risk.rule.options";
    public static final String OPEN_APP_READ = "open.app.read";
    public static final String OPEN_APP_DETAIL = "open.app.detail";
    public static final String OPEN_APP_OPTIONS = "open.app.options";
    public static final String OPEN_APP_STATUS = "open.app.status";
    public static final String SAAS_PLAN_DETAIL = "saas.plan.detail";
    public static final String SAAS_PLAN_WRITE = "saas.plan.write";
    public static final String GOV_ACCOUNT_READ = "gov.account.read";
    // 2026-12-08 P1 B-13：账号生命周期八类动作逐动作码（N-P2-6 一码一接口）
    public static final String GOV_ACCOUNT_CREATE = "gov.account.create";
    public static final String GOV_ACCOUNT_EDIT = "gov.account.edit";
    public static final String GOV_ACCOUNT_DISABLE = "gov.account.disable";
    public static final String GOV_ACCOUNT_ENABLE = "gov.account.enable";
    public static final String GOV_ACCOUNT_LOCK = "gov.account.lock";
    public static final String GOV_ACCOUNT_UNLOCK = "gov.account.unlock";
    public static final String GOV_ACCOUNT_RESET_PWD = "gov.account.resetpwd";
    public static final String GOV_ACCOUNT_FORCE_PWD = "gov.account.forcepwd";
    public static final String GOV_ACCOUNT_HANDOVER = "gov.account.handover";
    public static final String GOV_ACCOUNT_DETAIL = "gov.account.detail";
    public static final String GOV_ACCOUNT_MFA = "gov.account.mfa";
    public static final String GOV_ROLE_READ = "gov.role.read";
    /** §3.9 租户自建角色：只可从平台已发布权限点白名单勾选，且必须是管理员角色子集。 */
    public static final String GOV_ROLE_CREATE = "gov.role.create";
    public static final String GOV_ROLE_EDIT = "gov.role.edit";
    public static final String GOV_ROLE_DISABLE = "gov.role.disable";
    public static final String GOV_ROLE_VERSION = "gov.role.version";
    /**
     * §3.9 / §3.11.4 / §15.3 菜单配置：菜单定义与角色-菜单授权。
     *
     * <p>一码一接口（权限快照门禁 CODE_MULTI_OPERATION）：菜单树、角色已授权菜单、
     * 新建、编辑、启停、排序、授权各自独立，不复用同一个码。</p>
     */
    public static final String GOV_MENU_READ = "gov.menu.read";
    public static final String GOV_MENU_ROLE_READ = "gov.menu.role.read";
    public static final String GOV_MENU_CREATE = "gov.menu.create";
    public static final String GOV_MENU_EDIT = "gov.menu.edit";
    public static final String GOV_MENU_STATUS = "gov.menu.status";
    public static final String GOV_MENU_SORT = "gov.menu.sort";
    public static final String GOV_MENU_GRANT = "gov.menu.grant";

    /**
     * 组织架构 / 人员 / 菜单类型（§3.9、§3.11、§5.6.3、§18.1）。
     *
     * <p>与既有 {@code gov.menu.*} 独立命名：新模块用 {@code sys.*}，一个操作一个码。
     * 菜单相关旧码保留在注册表中供历史授权数据解释，但不再挂在新接口上。</p>
     */
    public static final String SYS_DEPT_READ = "sys.dept.read";
    public static final String SYS_DEPT_CREATE = "sys.dept.create";
    public static final String SYS_DEPT_EDIT = "sys.dept.edit";
    public static final String SYS_DEPT_STATUS = "sys.dept.status";
    public static final String SYS_DEPT_DELETE = "sys.dept.delete";

    public static final String SYS_POST_READ = "sys.post.read";
    public static final String SYS_POST_CREATE = "sys.post.create";
    public static final String SYS_POST_EDIT = "sys.post.edit";
    public static final String SYS_POST_STATUS = "sys.post.status";

    public static final String SYS_USER_READ = "sys.user.read";
    public static final String SYS_USER_CREATE = "sys.user.create";
    public static final String SYS_USER_EDIT = "sys.user.edit";
    public static final String SYS_USER_STATUS = "sys.user.status";
    public static final String SYS_USER_RESET_PWD = "sys.user.resetpwd";
    public static final String SYS_USER_ASSIGN_ROLE = "sys.user.assignrole";
    public static final String SYS_USER_ASSIGN_POST = "sys.user.assignpost";
    public static final String SYS_USER_DATA_SCOPE = "sys.user.datascope";

    public static final String SYS_MENU_READ = "sys.menu.read";
    public static final String SYS_MENU_ROLE_READ = "sys.menu.roleread";
    public static final String SYS_MENU_CREATE = "sys.menu.create";
    public static final String SYS_MENU_EDIT = "sys.menu.edit";
    public static final String SYS_MENU_DELETE = "sys.menu.delete";
    public static final String SYS_MENU_STATUS = "sys.menu.status";
    public static final String SYS_MENU_SORT = "sys.menu.sort";
    public static final String SYS_MENU_GRANT = "sys.menu.grant";
    public static final String SYS_ROLE_DATA_SCOPE_READ = "sys.role.datascoperead";
    public static final String SYS_ROLE_DATA_SCOPE = "sys.role.datascope";

    /** §3.12.2 我的视图：常用筛选可保存并随角色共享。 */
    public static final String GOV_VIEW_READ = "gov.view.read";
    public static final String GOV_VIEW_WRITE = "gov.view.write";
    public static final String FINANCE_PROFIT_DETAIL = "finance.profit.detail";
    public static final String SAAS_TENANT_PAGE = "saas.tenant.page";
    public static final String SAAS_TENANT_DETAIL = "saas.tenant.detail";
    public static final String SAAS_TENANT_STATUS = "saas.tenant.status";
    public static final String SAAS_TENANT_EXPORT = "saas.tenant.export";
    // 2026-12-08 P1 B-20：注销六闸 / 转签 / 停机档位逐动作码（N-P2-6 一码一接口）
    public static final String SAAS_TENANT_CANCEL_CHECK = "saas.tenant.cancelcheck";
    public static final String SAAS_TENANT_DEGRADE_READ = "saas.tenant.degraderead";
    public static final String SAAS_TENANT_DEGRADE_APPLY = "saas.tenant.degradeapply";
    public static final String SAAS_TENANT_SIGNOVER_CREATE = "saas.tenant.signovercreate";
    public static final String SAAS_TENANT_SIGNOVER_COMPLETE = "saas.tenant.signovercomplete";
    public static final String SAAS_TENANT_SIGNOVER_LIST = "saas.tenant.signoverlist";
    public static final String SAAS_TENANT_SIGNOVER_CLEAR = "saas.tenant.signoverclear";
    public static final String SAAS_BILL_PAGE = "saas.bill.page";
    public static final String SAAS_BILL_DETAIL = "saas.bill.detail";
    public static final String SAAS_BILL_EXPORT = "saas.bill.export";
    public static final String SAAS_RENEWAL_PAGE = "saas.renewal.page";
    public static final String SAAS_RENEWAL_DETAIL = "saas.renewal.detail";
    public static final String SAAS_RENEWAL_EXPORT = "saas.renewal.export";
    public static final String EXPORT_TASK_READ = "export.task.read";
    public static final String EXPORT_TASK_DOWNLOAD = "export.task.download";
    // 2026-12-05 P2-14 B3a：服务商端 P-SP-02/03/05/10
    public static final String SP_MERCHANT_READ = "sp.merchant.read";
    public static final String SP_MERCHANT_DETAIL = "sp.merchant.detail";
    public static final String SP_MERCHANT_APPLY = "sp.merchant.apply";
    public static final String SP_SOURCE_READ = "sp.source.read";
    public static final String SP_SOURCE_DETAIL = "sp.source.detail";
    /** §5.6.3 / §18.1：服务商子账号与角色（SERVICE_PROVIDER 子集，不得含平台专属码）。 */
    public static final String SP_STAFF_READ = "sp.staff.read";
    public static final String SP_STAFF_CREATE = "sp.staff.create";
    public static final String SP_STAFF_ROLE = "sp.staff.role";
    public static final String SP_STAFF_STATUS = "sp.staff.status";
    /** §18.1：服务商侧资质台账（只看自家商户）。 */
    public static final String SP_QUALIFICATION_READ = "sp.qualification.read";
    /** §18.1：服务商侧渠道授权状态与待重授权提醒。 */
    public static final String SP_CHANNELAUTH_READ = "sp.channelauth.read";
    public static final String SP_AGENT_READ = "sp.agent.read";
    public static final String SP_AGENT_CREATE = "sp.agent.create";
    public static final String SP_AGENT_STATUS = "sp.agent.status";
    public static final String SP_PROFILE_SELF_READ = "sp.profile.self.read";
    public static final String SP_PROFILE_UPDATE = "sp.profile.update";
    // 2026-12-05 P2-14 B3b：P-SP-04/06/07/08/09
    // 2026-12-05 P2-14 B4b：商户端 P-MC-03/05/07/08/09/10/11
    // 2026-12-05 P2-14 B5：直连端 P-DM-01～05
    // 2026-12-05 P2-14 B6a：B1 页面导出槽位
    // 2026-12-06 P2-14 B6b：OP 页面审核/状态动作
    public static final String CHANNEL_CHANNEL_STATUS = "channel.channel.status";
    public static final String SP_PROFILE_REVIEW = "sp.profile.review";
    public static final String MERCHANT_PROFILE_REVIEW = "merchant.profile.review";
    /** §5.5 / §6.11.1：商户停用（经作业单，禁止裸改 status）。 */
    public static final String MERCHANT_PROFILE_STATUS = "merchant.profile.status";
    /** §7.1.4：直连商户停用/注销。 */
    public static final String MERCHANT_DIRECT_STATUS = "merchant.direct.status";
    /** §7.1.1 / §7.1.3：直连商户建档 / 编辑 / 重新签约 / 关合单。 */
    public static final String MERCHANT_DIRECT_WRITE = "merchant.direct.write";
    /** §5.4 / §5.5：服务商停用与清退。 */
    public static final String MERCHANT_SP_REVIEW = "merchant.sp.review";
    public static final String SAAS_TENANT_CLOSE = "saas.tenant.close";
    public static final String CHANNEL_CHANNEL_EXPORT = "channel.channel.export";
    public static final String CHANNEL_SOURCE_EXPORT = "channel.source.export";
    public static final String SP_PROFILE_EXPORT = "sp.profile.export";
    public static final String MERCHANT_PROFILE_EXPORT = "merchant.profile.export";
    public static final String MERCHANT_DIRECT_EXPORT = "merchant.direct.export";
    public static final String DM_HOME_READ = "dm.home.read";
    public static final String DM_TRADE_READ = "dm.trade.read";
    public static final String DM_TRADE_DETAIL = "dm.trade.detail";
    public static final String DM_SETTLEMENT_READ = "dm.settlement.read";
    public static final String DM_SETTLEMENT_DETAIL = "dm.settlement.detail";
    public static final String DM_APP_READ = "dm.app.read";
    public static final String DM_APP_CREATE = "dm.app.create";
    public static final String DM_APP_ROTATE = "dm.app.rotate";
    public static final String DM_PROFILE_READ = "dm.profile.read";
    public static final String DM_PROFILE_UPDATE = "dm.profile.update";
    public static final String DM_REFUND_APPLY = "dm.refund.apply";
    public static final String DM_PROFILE_SUBMIT = "dm.profile.submit";
    // 2026-12-06 P2-14 B6c：商户交易导出/结算单下载
    public static final String MCH_TRADE_EXPORT = "mch.trade.export";
    public static final String MCH_SETTLEMENT_DOWNLOAD = "mch.settlement.download";
    public static final String MCH_EXPORT_TASK_READ = "mch.export.task.read";
    public static final String MCH_EXPORT_TASK_DOWNLOAD = "mch.export.task.download";
    public static final String MCH_REFUND_READ = "mch.refund.read";
    public static final String MCH_REFUND_DETAIL = "mch.refund.detail";
    public static final String MCH_REFUND_APPLY = "mch.refund.apply";
    public static final String MCH_RECON_READ = "mch.recon.read";
    public static final String MCH_RECON_DETAIL = "mch.recon.detail";
    public static final String MCH_STORE_READ = "mch.store.read";
    public static final String MCH_STORE_WRITE = "mch.store.write";
    public static final String MCH_TERMINAL_READ = "mch.terminal.read";
    public static final String MCH_TERMINAL_WRITE = "mch.terminal.write";
    public static final String MCH_APP_READ = "mch.app.read";
    public static final String MCH_APP_WRITE = "mch.app.write";
    public static final String MCH_STAFF_READ = "mch.staff.read";
    public static final String MCH_TICKET_READ = "mch.ticket.read";
    public static final String MCH_TICKET_DETAIL = "mch.ticket.detail";
    public static final String MCH_TICKET_CREATE = "mch.ticket.create";
    public static final String MCH_TICKET_REPLY = "mch.ticket.reply";
    /** 2026-12-06 GV-31：商户端已发布公告（01/08 商户端“公告与帮助”）。 */
    public static final String MCH_ANNOUNCEMENT_READ = "mch.announcement.read";
    // 2026-12-05 B4b 动作补齐（V32）
    public static final String MCH_REFUND_APPROVE = "mch.refund.approve";
    public static final String MCH_REFUND_EXECUTE = "mch.refund.execute";
    public static final String MCH_RECON_DOWNLOAD = "mch.recon.download";
    public static final String MCH_STORE_STATUS = "mch.store.status";
    public static final String MCH_TERMINAL_UNBIND = "mch.terminal.unbind";
    public static final String MCH_APP_ROTATE = "mch.app.rotate";
    public static final String MCH_APP_STATUS = "mch.app.status";
    public static final String MCH_STAFF_CREATE = "mch.staff.create";
    public static final String MCH_STAFF_ROLE = "mch.staff.role";
    public static final String MCH_STAFF_STATUS = "mch.staff.status";
    /** §18.1：商户端风险处置查看（只读，冻结/限制新增记录）。 */
    public static final String MCH_RISK_READ = "mch.risk.read";
    public static final String SP_HOME_READ = "sp.home.read";
    // 2026-12-05 P2-14 B4a：商户端 P-MC-01/02/04/06/12
    public static final String MCH_HOME_READ = "mch.home.read";
    public static final String MCH_TRADE_READ = "mch.trade.read";
    public static final String MCH_TRADE_DETAIL = "mch.trade.detail";
    public static final String MCH_SETTLEMENT_READ = "mch.settlement.read";
    public static final String MCH_SETTLEMENT_DETAIL = "mch.settlement.detail";
    public static final String MCH_INVOICE_READ = "mch.invoice.read";
    public static final String MCH_INVOICE_DETAIL = "mch.invoice.detail";
    public static final String MCH_INVOICE_APPLY = "mch.invoice.apply";
    public static final String MCH_PROFILE_READ = "mch.profile.read";
    public static final String MCH_PROFILE_UPDATE = "mch.profile.update";
    // B5 权限四族覆盖：legacy 商户进件/实体入口
    public static final String MCH_APPLY_READ = "mch.apply.read";
    public static final String MCH_APPLY_WRITE = "mch.apply.write";
    public static final String MCH_ENTITY_READ = "mch.entity.read";
    public static final String MCH_ENTITY_WRITE = "mch.entity.write";
    public static final String SP_ROUTE_VIEW = "sp.route.view";
    public static final String SP_PROFIT_READ = "sp.profit.read";
    public static final String SP_PROFIT_DETAIL = "sp.profit.detail";
    public static final String SP_SETTLEMENT_READ = "sp.settlement.read";
    public static final String SP_SETTLEMENT_DETAIL = "sp.settlement.detail";
    public static final String SP_INVOICE_READ = "sp.invoice.read";
    public static final String SP_INVOICE_DETAIL = "sp.invoice.detail";
    public static final String SP_INVOICE_APPLY = "sp.invoice.apply";
    public static final String SP_TICKET_READ = "sp.ticket.read";
    public static final String SP_TICKET_DETAIL = "sp.ticket.detail";
    public static final String SP_TICKET_CREATE = "sp.ticket.create";
    /** V27：服务商工单回复。 */
    public static final String SP_TICKET_REPLY = "sp.ticket.reply";
    /** 2026-12-06 GV-31：服务商端已发布公告（01/08 服务商端“公告与工单”）。 */
    public static final String SP_ANNOUNCEMENT_READ = "sp.announcement.read";
    // 2026-12-05 P2-14 B3a 动作补齐：P-SP-02 审核/变更、P-SP-05 推广员、P-SP-10 提交审核
    public static final String SP_MERCHANT_REVIEW = "sp.merchant.review";
    public static final String SP_MERCHANT_CHANGE = "sp.merchant.change";
    public static final String SP_PROMOTER_READ = "sp.promoter.read";
    public static final String SP_PROMOTER_CREATE = "sp.promoter.create";
    public static final String SP_PROMOTER_STATUS = "sp.promoter.status";
    public static final String SP_PROMOTER_RELATION_READ = "sp.promoter.relation.read";
    public static final String SP_PROFILE_SUBMIT = "sp.profile.submit";
    public static final String FINANCE_RECON_DIFF_READ = "finance.recon.diffread";
    public static final String FINANCE_RECON_FILE_READ = "finance.recon.fileread";
    public static final String ROUTE_RULE_READ = "route.rule.read";
    public static final String ROUTE_WEIGHT_READ = "route.weight.read";
    public static final String ROUTE_DEGRADE_READ = "route.degrade.read";
    public static final String ROUTE_RECOVER_WRITE = "route.recover.write";
    public static final String FINANCE_SETTLEMENT_BALANCE_READ = "finance.settlement.balanceread";
    public static final String FINANCE_SETTLEMENT_FLOW_READ = "finance.settlement.flowread";
    public static final String FINANCE_SETTLEMENT_VOUCHER_READ = "finance.settlement.voucherread";
    public static final String FINANCE_PAYOUT_CREATE = "finance.payout.create";
    public static final String FINANCE_PAYOUT_PAID = "finance.payout.paid";
    public static final String FINANCE_PAYOUT_FAIL = "finance.payout.fail";
    public static final String FINANCE_SPLIT_CREATE = "finance.split.create";
    public static final String FINANCE_PROFIT_BILL = "finance.profit.bill";
    public static final String RISK_RULE_ROLLBACK = "risk.rule.rollback";
    public static final String RISK_RULE_DISABLE = "risk.rule.disable";
    public static final String RISK_LIST_REMOVE = "risk.list.remove";
    public static final String RISK_LEVEL_HISTORY = "risk.level.history";
    public static final String RISK_LEVEL_ASSESS = "risk.level.assess";
    public static final String RISK_HOLD_CHECK = "risk.hold.check";
    public static final String JOB_START = "job.start";
    public static final String JOB_FINISH = "job.finish";
    // 2026-12-05 F-02 补齐：管理端逐接口真实权限码
    public static final String CHANNEL_CAPABILITY_WRITE = "channel.capability.write";
    public static final String CHANNEL_CONFIG_WRITE = "channel.config.write";
    public static final String CHANNEL_MAINTENANCE_WRITE = "channel.maintenance.write";
    public static final String CHANNEL_CAPACITY_WRITE = "channel.capacity.write";
    public static final String CHANNEL_COST_WRITE = "channel.cost.write";
    public static final String ROUTE_WEIGHT_WRITE = "route.weight.write";
    public static final String ROUTE_DEGRADE_WRITE = "route.degrade.write";
    public static final String FINANCE_PROFIT_WRITE = "finance.profit.write";
    public static final String FINANCE_INVOICE_READ = "finance.invoice.read";
    public static final String FINANCE_PAYOUT_READ = "finance.payout.read";
    public static final String RISK_LIST_WRITE = "risk.list.write";
    public static final String RISK_EVALUATE = "risk.evaluate";
    public static final String RISK_LEVEL_READ = "risk.level.read";
    public static final String RISK_LEVEL_WRITE = "risk.level.write";
    public static final String RISK_INSPECTION_READ = "risk.inspection.read";
    public static final String RISK_INSPECTION_WRITE = "risk.inspection.write";
    public static final String RISK_AML_READ = "risk.aml.read";
    public static final String RISK_AML_WRITE = "risk.aml.write";
    public static final String GOV_TICKET_READ = "gov.ticket.read";
    // 2026-12-06 GV-31 公告管理（V44）：管理端五码，一 operation 一码。
    public static final String GOV_ANNOUNCEMENT_PAGE = "gov.announcement.page";
    public static final String GOV_ANNOUNCEMENT_DETAIL = "gov.announcement.detail";
    public static final String GOV_ANNOUNCEMENT_WRITE = "gov.announcement.write";
    public static final String GOV_ANNOUNCEMENT_PUBLISH = "gov.announcement.publish";
    public static final String GOV_ANNOUNCEMENT_OFFLINE = "gov.announcement.offline";
    public static final String GOV_ALERT_READ = "gov.alert.read";
    public static final String GOV_ALERT_WRITE = "gov.alert.write";
    public static final String GOV_APPROVAL_READ = "gov.approval.read";
    public static final String NOTIFY_MESSAGE_READ = "notify.message.read";
    public static final String NOTIFY_MESSAGE_RESEND = "notify.message.resend";
    public static final String NOTIFY_ENDPOINT_WRITE = "notify.endpoint.write";
    public static final String JOB_READ = "job.definition.read";
    public static final String JOB_EXECUTE = "job.execute";
    /** S09：执行记录查询。 */
    public static final String JOB_RECORD_READ = "job.record.read";
    public static final String JOB_RERUN = "job.rerun";
    /** §15.4.2：任务定义新建/编辑/停用/启用/复制（定义是配置，与执行分离）。 */
    public static final String JOB_DEFINITION_WRITE = "job.definition.write";
    /**
     * §15.4.2 逐动作码：N-P2-6「一码一接口」，一个 operation 一个码。
     * 旧的 {@link #JOB_DEFINITION_WRITE} 保留为语义聚合标签（不再挂在接口上）。
     */
    public static final String JOB_DEFINITION_READ = "job.definition.get";
    public static final String JOB_DEFINITION_CREATE = "job.definition.create";
    public static final String JOB_DEFINITION_EDIT = "job.definition.edit";
    public static final String JOB_DEFINITION_DISABLE = "job.definition.disable";
    public static final String JOB_DEFINITION_ENABLE = "job.definition.enable";
    public static final String JOB_DEFINITION_COPY = "job.definition.copy";

    /** §5.7 逐动作码：N-P2-6「一码一接口」。 */
    public static final String RATE_DETAIL = "rate.version.detail";
    public static final String RATE_SAVE = "rate.version.save";
    public static final String RATE_BATCH = "rate.version.batch";
    public static final String RATE_APPROVE_STEP = "rate.version.approval";
    public static final String RATE_EFFECT = "rate.version.effect";

    /** §7.1 直连逐动作码：N-P2-6「一码一接口」。 */
    public static final String MERCHANT_DIRECT_PAGE = "merchant.direct.page";
    public static final String MERCHANT_DIRECT_CREATE = "merchant.direct.create";
    public static final String MERCHANT_DIRECT_UPDATE = "merchant.direct.update";
    public static final String MERCHANT_DIRECT_RESIGN = "merchant.direct.resign";
    public static final String MERCHANT_DIRECT_COMBINE_DISABLE = "merchant.direct.combinedisable";
    public static final String MERCHANT_DIRECT_CLOSE = "merchant.direct.close";

    /** §5.5 停用作业链逐动作码：N-P2-6「一码一接口」。 */
    public static final String MERCHANT_DEACTIVATE_LIST = "merchant.deactivate.list";
    public static final String MERCHANT_DEACTIVATE_DETAIL = "merchant.deactivate.detail";
    public static final String MERCHANT_DEACTIVATE_ITEMS = "merchant.deactivate.items";
    public static final String MERCHANT_DEACTIVATE_ADVANCE = "merchant.deactivate.advance";
    public static final String MERCHANT_DEACTIVATE_APPROVE = "merchant.deactivate.approve";
    public static final String SP_MERCHANT_STATUS = "sp.merchant.status";

    /** §15.6 日志中心逐动作码：N-P2-6「一码一接口」。 */
    public static final String GOV_AUDIT_LOG_SEARCH = "gov.audit.log.search";
    public static final String GOV_AUDIT_LOG_DETAIL = "gov.audit.log.detail";
    public static final String GOV_AUDIT_LOG_TRACE = "gov.audit.log.trace";
    public static final String GOV_AUDIT_LOG_CHAIN_VERIFY = "gov.audit.log.chainverify";
    public static final String GOV_AUDIT_LOG_CATEGORIES = "gov.audit.log.categories";

    /** §4.12 号源凭证逐动作码：N-P2-6「一码一接口」。 */
    public static final String CHANNEL_CREDENTIAL_LIST = "channel.credential.list";
    public static final String CHANNEL_CREDENTIAL_EXPIRING = "channel.credential.expiring";
    public static final String CHANNEL_CREDENTIAL_ACTIVATE = "channel.credential.activate";

    /** 商户/KYC/保证金/直连/渠道/对账逐动作码（N-P2-6 拆分）。 */
    public static final String MERCHANT_PROFILE_CREATE = "merchant.profile.create";
    /** S04 / 裁决 20：商户租户脏数据只读报告（tenant_id <> mch_no）。 */
    public static final String MERCHANT_PROFILE_READMISMATCH = "merchant.profile.readmismatch";
    /** S04 / §6.12：商户资质台账（一证一档：登记/换证 + 商户详情展示）。 */
    public static final String MERCHANT_QUALIFICATION_READ = "merchant.qualification.read";
    public static final String MERCHANT_QUALIFICATION_WRITE = "merchant.qualification.write";
    /** S04 / W18：进件资料补录（证件/联系人/门店/银行组数据源）。 */
    public static final String MERCHANT_APPLYMENT_PROFILE = "merchant.applyment.profile";
    public static final String MERCHANT_KYC_READ = "merchant.kyc.read";
    public static final String MERCHANT_KYC_SUBMIT = "merchant.kyc.submit";
    public static final String MERCHANT_KYC_APPROVE = "merchant.kyc.approve";
    public static final String MERCHANT_KYC_REJECT = "merchant.kyc.reject";
    public static final String FINANCE_GUARANTEE_READ = "finance.guarantee.read";
    public static final String FINANCE_GUARANTEE_PAY = "finance.guarantee.pay";
    public static final String FINANCE_GUARANTEE_FREEZE = "finance.guarantee.freeze";
    public static final String FINANCE_GUARANTEE_DEDUCT = "finance.guarantee.deduct";
    public static final String FINANCE_GUARANTEE_REFUND = "finance.guarantee.refund";
    public static final String FINANCE_PROFIT_CALC_CHAIN = "finance.profit.calcchain";
    public static final String FINANCE_RECON_DIFF_HANDLE = "finance.recon.diffhandle";
    public static final String FINANCE_RECON_BATCH_CREATE = "finance.recon.batchcreate";
    public static final String TRADE_ABNORMAL_CLOSE = "trade.abnormal.close";
    public static final String TRADE_ABNORMAL_DISPOSE = "trade.abnormal.dispose";
    public static final String CHANNEL_CHANNEL_CREATE = "channel.channel.create";
    public static final String CHANNEL_SOURCE_CREATE = "channel.source.create";

    /** 直连商户渠道接入凭据（含密钥）：读写分离授权，见 platform V29。 */
    public static final String CHANNEL_SECRET_READ = "channel.secret.read";
    public static final String CHANNEL_SECRET_WRITE = "channel.secret.write";

    /** 运营端工作台聚合读权限（/v1/admin/workbench），见 platform V30。 */
    public static final String ADMIN_WORKBENCH_READ = "admin.workbench.read";
    public static final String SAAS_TENANT_CREATE = "saas.tenant.create";
    public static final String SAAS_TENANT_UPDATE = "saas.tenant.update";
    public static final String SAAS_TENANT_DELETE = "saas.tenant.delete";

    public static final String MERCHANT_APPLY_REVIEW = "merchant.apply.review";

    // 2026-12-09 B-24/B-25 接线：号源分配（§4.10.4）与审批升级/灰度（§15.1、§8.4）
    public static final String CHANNEL_ALLOCATION_READ = "channel.allocation.read";
    public static final String CHANNEL_ALLOCATION_BY_MERCHANT = "channel.allocation.bymch";
    public static final String CHANNEL_ALLOCATION_GRANT = "channel.allocation.grant";
    public static final String CHANNEL_ALLOCATION_REVOKE = "channel.allocation.revoke";
    public static final String CHANNEL_ALLOCATION_QUOTA = "channel.allocation.quota";
    public static final String CHANNEL_ALLOCATION_QUOTA_READ = "channel.allocation.quotaread";
    public static final String GOV_APPROVAL_ESCALATE = "gov.approval.escalate";
    /** S09：审批中心补齐——创建审批单（POST /v1/admin/approvals）。 */
    public static final String GOV_APPROVAL_CREATE = "gov.approval.create";
    /** S09 / §15.6：渠道交互日志与安全事件日志的查询码（日志中心 category 路由）。 */
    public static final String GOV_AUDIT_LOG_CHANNELREAD = "gov.audit.log.channelread";
    public static final String GOV_AUDIT_LOG_SECURITYREAD = "gov.audit.log.securityread";
    public static final String ROUTE_GRAY_READ = "route.gray.read";
    public static final String ROUTE_GRAY_LIST = "route.gray.list";
    public static final String ROUTE_GRAY_START = "route.gray.start";
    public static final String ROUTE_GRAY_PROMOTE = "route.gray.promote";
    public static final String ROUTE_GRAY_ROLLBACK = "route.gray.rollback";

    // V105（S07）：分账接收方建档/授权/查询（§10.2）与提现状态机（§10.4）
    public static final String FINANCE_SPLITRECEIVER_WRITE = "finance.splitreceiver.write";
    public static final String FINANCE_SPLITRECEIVER_READ = "finance.splitreceiver.read";
    public static final String FINANCE_WITHDRAW_WRITE = "finance.withdraw.write";
    public static final String FINANCE_WITHDRAW_READ = "finance.withdraw.read";
    /** V109（S12 / §9.12）：L0 通道商主档列表/详情（平台端点）。 */
    public static final String CHANNEL_PROVIDER_READ = "channel.provider.read";
    public static final String CHANNEL_PROVIDER_DETAIL = "channel.provider.detail";

    public static final Set<String> ALL = Set.copyOf(List.of(
            TRADE_PAYMENT_CREATE, TRADE_ORDER_READ, TRADE_REFUND_CREATE, TRADE_REFUND_READ,
            TRADE_REFUND_WRITE, TRADE_ABNORMAL_WRITE,
            FINANCE_SETTLEMENT_READ, FINANCE_SETTLEMENT_CONFIRM, FINANCE_PAYOUT_SUBMIT,
            FINANCE_PAYOUT_REVIEW, FINANCE_ADJUST_CREATE, FINANCE_ADJUST_REVIEW,
            FINANCE_ADJUST_WRITE, FINANCE_ADJUST_EXECUTE,
            DISPUTE_CASE_WRITE, DISPUTE_CASE_FREEZE, DISPUTE_CASE_EVIDENCE,
            DISPUTE_CASE_ADJUDICATE, DISPUTE_CASE_READ,
            GOVERN_DUALCONFIRM_INITIATE, GOVERN_DUALCONFIRM_DECIDE, GOVERN_DUALCONFIRM_READ,
            CHANNEL_MAPPING_PREVIEW, MERCHANT_CHANNELMAPPING_STATUS, MERCHANT_CHANNELMAPPING_EXPIRE,
            MERCHANT_CHANNELMAPPING_TOKEN, MERCHANT_QUALIFICATION_EXPIRING,
            FINANCE_PROFITBILL_LEGACYREAD, FINANCE_PROFITBILL_LEGACYREASSIGN,
            FINANCE_PROFITBILL_LEGACYVOID, FINANCE_RECON_DIFF_PREPARE,
            FINANCE_PAYOUT_RECEIPT, FINANCE_PAYOUT_RECEIPT_MATCH, FINANCE_PAYOUT_RETURNED,
            FINANCE_SPLITRECEIVER_AUTH, FINANCE_WITHDRAW_REVIEW, FINANCE_WITHDRAW_SUBMIT,
            FINANCE_WITHDRAW_PAID, FINANCE_WITHDRAW_FAILED, DISPUTE_CASE_DETAIL,
            CHANNEL_AUTHTOKEN_READ, CHANNEL_AUTHTOKEN_REQUEST, CHANNEL_AUTHTOKEN_COMPLETE,
            CHANNEL_AUTHTOKEN_EXCHANGE, CHANNEL_AUTHTOKEN_REFRESH, CHANNEL_AUTHTOKEN_REVOKE,
            FINANCE_PROFIT_READ, FINANCE_INVOICE_WRITE, FINANCE_PROFITBILL_LEGACYHANDLE, FINANCE_RECON_READ,
            RISK_RULE_READ, RISK_RULE_UPDATE, RISK_LIST_READ,
            CHANNEL_SOURCE_READ, CHANNEL_SOURCE_READINESS, CHANNEL_ACCOUNT_ONLINE, CHANNEL_COST_READ,
            MERCHANT_PROFILE_READ, MERCHANT_PROFILE_WRITE, MERCHANT_FEE_UPDATE,
            MERCHANT_APP_KEY_RESET, MERCHANT_APP_WRITE, MERCHANT_STORE_WRITE,
            MERCHANT_TERMINAL_WRITE, MERCHANT_STAFF_WRITE, MERCHANT_AGENT_WRITE,
            ROUTE_DECISION_READ, ROUTE_RULE_WRITE,
            GOV_CONFIG_READ, GOV_APPROVAL_WRITE, GOV_ACTAS_APPLY, GOV_ACTAS_APPROVE,
            GOV_AUDIT_EXPORT, GOV_AUDIT_READ,
            SAAS_PLAN_READ, SAAS_TENANT_READ, SAAS_BILL_READ, SAAS_RENEWAL_READ,
            TICKET_WRITE, SP_PROFILE_WRITE,
            CHANNEL_CAPABILITY_WRITE, CHANNEL_CONFIG_WRITE, CHANNEL_MAINTENANCE_WRITE,
            CHANNEL_CAPACITY_WRITE, CHANNEL_COST_WRITE,
            ROUTE_WEIGHT_WRITE, ROUTE_DEGRADE_WRITE,
            FINANCE_PROFIT_WRITE, FINANCE_INVOICE_READ, FINANCE_PAYOUT_READ,
            RISK_LIST_WRITE, RISK_EVALUATE, RISK_LEVEL_READ, RISK_LEVEL_WRITE,
            RISK_INSPECTION_READ, RISK_INSPECTION_WRITE, RISK_AML_READ, RISK_AML_WRITE,
            GOV_TICKET_READ, GOV_ALERT_READ, GOV_ALERT_WRITE, GOV_APPROVAL_READ,
            GOV_ANNOUNCEMENT_PAGE, GOV_ANNOUNCEMENT_DETAIL, GOV_ANNOUNCEMENT_WRITE,
            GOV_ANNOUNCEMENT_PUBLISH, GOV_ANNOUNCEMENT_OFFLINE,
            NOTIFY_MESSAGE_READ, NOTIFY_MESSAGE_RESEND, NOTIFY_ENDPOINT_WRITE,
            JOB_READ, JOB_EXECUTE, JOB_RECORD_READ, JOB_RERUN, JOB_DEFINITION_WRITE, MERCHANT_APPLY_REVIEW,
            JOB_DEFINITION_READ, JOB_DEFINITION_CREATE, JOB_DEFINITION_EDIT, JOB_DEFINITION_DISABLE,
            JOB_DEFINITION_ENABLE, JOB_DEFINITION_COPY,
            RATE_DETAIL, RATE_SAVE, RATE_BATCH, RATE_APPROVE_STEP, RATE_EFFECT,
            MERCHANT_DIRECT_PAGE, MERCHANT_DIRECT_CREATE, MERCHANT_DIRECT_UPDATE,
            MERCHANT_DIRECT_RESIGN, MERCHANT_DIRECT_COMBINE_DISABLE, MERCHANT_DIRECT_CLOSE,
            MERCHANT_DEACTIVATE_LIST, MERCHANT_DEACTIVATE_DETAIL, MERCHANT_DEACTIVATE_ITEMS,
            MERCHANT_DEACTIVATE_ADVANCE, MERCHANT_DEACTIVATE_APPROVE, SP_MERCHANT_STATUS,
            GOV_AUDIT_LOG_SEARCH, GOV_AUDIT_LOG_DETAIL, GOV_AUDIT_LOG_TRACE,
            GOV_AUDIT_LOG_CHAIN_VERIFY, GOV_AUDIT_LOG_CATEGORIES,
            CHANNEL_CREDENTIAL_LIST, CHANNEL_CREDENTIAL_EXPIRING, CHANNEL_CREDENTIAL_ACTIVATE,
            MERCHANT_PROFILE_CREATE, MERCHANT_KYC_READ, MERCHANT_KYC_SUBMIT, MERCHANT_KYC_APPROVE,
            MERCHANT_KYC_REJECT, FINANCE_GUARANTEE_READ, FINANCE_GUARANTEE_PAY,
            MERCHANT_QUALIFICATION_READ, MERCHANT_QUALIFICATION_WRITE, MERCHANT_APPLYMENT_PROFILE,
            FINANCE_GUARANTEE_FREEZE, FINANCE_GUARANTEE_DEDUCT, FINANCE_GUARANTEE_REFUND,
            FINANCE_PROFIT_CALC_CHAIN, FINANCE_RECON_DIFF_HANDLE, FINANCE_RECON_BATCH_CREATE,
            TRADE_ABNORMAL_CLOSE, TRADE_ABNORMAL_DISPOSE, CHANNEL_CHANNEL_CREATE,
            CHANNEL_SOURCE_CREATE, SAAS_TENANT_CREATE,
            CHANNEL_SECRET_READ, CHANNEL_SECRET_WRITE, ADMIN_WORKBENCH_READ,
            RISK_HOLD_READ, RISK_HOLD_WRITE, RISK_HOLD_RELEASE,
            RISK_EVIDENCE_READ, RISK_EVIDENCE_WRITE,
            RISK_JUDICIAL_READ, RISK_JUDICIAL_WRITE, RISK_JUDICIAL_EXECUTE,
            RISK_DISPOSITION_READ, RISK_DISPOSITION_WRITE,
            FINANCE_RECON_WRITE, FINANCE_SETTLEMENT_WRITE, SAAS_BILL_WRITE,
            CHANNEL_CHANNEL_READ, CHANNEL_PARAM_READ, CHANNEL_CAPACITY_READ,
            CHANNEL_STATUSMAP_READ, CHANNEL_MAINTENANCE_READ, CHANNEL_SCENE_READ,
            CHANNEL_HEALTH_READ, CHANNEL_APPID_READ, CHANNEL_CATEGORY_READ,
            CHANNEL_CAPABILITY_READ, CHANNEL_SCENE_WRITE, CHANNEL_PARAM_WRITE,
            CHANNEL_APPID_WRITE, CHANNEL_CATEGORY_WRITE, CHANNEL_CAPACITY_RESERVE,
            CHANNEL_CREDENTIAL_READ, CHANNEL_CREDENTIAL_WRITE,
            MERCHANT_CHANNELMAPPING_READ, MERCHANT_CHANNELMAPPING_WRITE,
            CHANNEL_AUTHTOKEN_WRITE,
            CHANNEL_MAPPING_MIGRATE,
            MERCHANT_PROFILE_READMISMATCH,
            RATE_READ, RATE_TRIAL, RATE_WRITE, RATE_APPROVE, RATE_ROLLBACK, RATE_SELF_ADJUST,
            PROFIT_RULE_READ, PROFIT_RULE_WRITE,
            MERCHANT_PROFILE_DETAIL, MERCHANT_APPLYMENT_READ, MERCHANT_APPLYMENT_SUBMIT,
            MERCHANT_ENTITY_READ,
            MERCHANT_ENTITY_TYPE_READ, SAAS_SUBSCRIPTION_WRITE, SAAS_USAGE_WRITE,
            SAAS_BILL_ADJUST, SAAS_BILL_PAID, SAAS_BILL_VOID,
            FINANCE_RECON_RUN, FINANCE_RECON_NEXT_ROUND, FINANCE_RECON_AUTO_CLOSE,
            FINANCE_RECON_FILE_PARSE, FINANCE_RECON_DIFF_READ, FINANCE_RECON_FILE_READ,
            ROUTE_RULE_READ, ROUTE_WEIGHT_READ,
            ROUTE_DEGRADE_READ, ROUTE_RECOVER_WRITE, FINANCE_SETTLEMENT_BALANCE_READ,
            FINANCE_SETTLEMENT_FLOW_READ, FINANCE_SETTLEMENT_VOUCHER_READ,
            FINANCE_PAYOUT_CREATE, FINANCE_PAYOUT_PAID, FINANCE_PAYOUT_FAIL,
            FINANCE_SPLIT_CREATE, FINANCE_PROFIT_BILL, RISK_RULE_ROLLBACK,
            RISK_RULE_DISABLE, RISK_LIST_REMOVE, RISK_LEVEL_HISTORY, RISK_LEVEL_ASSESS,
            RISK_HOLD_CHECK, JOB_START, JOB_FINISH,
            CHANNEL_CHANNEL_DETAIL, CHANNEL_CHANNEL_OPTIONS, CHANNEL_SOURCE_DETAIL,
            CHANNEL_SOURCE_OPTIONS, MERCHANT_PROFILE_PAGE, SP_PROFILE_READ, SP_PROFILE_DETAIL,
            MERCHANT_DIRECT_READ, MERCHANT_DIRECT_DETAIL,
            ROUTE_RULE_DETAIL, ROUTE_RULE_OPTIONS, ROUTE_RULE_STATUS,
            TRADE_ORDER_PAGE, TRADE_ORDER_DETAIL, TRADE_ORDER_CLOSE, TRADE_ABNORMAL_READ,
            TRADE_ORDER_EXPORT, FINANCE_SETTLEMENT_DETAIL, FINANCE_SETTLEMENT_EXPORT,
            RISK_RULE_DETAIL, RISK_RULE_OPTIONS, OPEN_APP_READ, OPEN_APP_DETAIL,
            OPEN_APP_OPTIONS, OPEN_APP_STATUS, SAAS_PLAN_DETAIL, SAAS_PLAN_WRITE,
            GOV_ACCOUNT_READ, GOV_ROLE_READ, GOV_ROLE_CREATE, GOV_ROLE_EDIT, GOV_ROLE_DISABLE,
            GOV_ROLE_VERSION, GOV_MENU_READ, GOV_MENU_ROLE_READ, GOV_MENU_CREATE, GOV_MENU_EDIT,
            GOV_MENU_STATUS, GOV_MENU_SORT, GOV_MENU_GRANT,
            SYS_DEPT_READ, SYS_DEPT_CREATE, SYS_DEPT_EDIT, SYS_DEPT_STATUS, SYS_DEPT_DELETE,
            SYS_POST_READ, SYS_POST_CREATE, SYS_POST_EDIT, SYS_POST_STATUS,
            SYS_USER_READ, SYS_USER_CREATE, SYS_USER_EDIT, SYS_USER_STATUS,
            SYS_USER_RESET_PWD, SYS_USER_ASSIGN_ROLE, SYS_USER_ASSIGN_POST, SYS_USER_DATA_SCOPE,
            SYS_MENU_READ, SYS_MENU_ROLE_READ, SYS_MENU_CREATE, SYS_MENU_EDIT,
            SYS_MENU_STATUS, SYS_MENU_SORT, SYS_MENU_GRANT, SYS_MENU_DELETE,
            SYS_ROLE_DATA_SCOPE_READ, SYS_ROLE_DATA_SCOPE,
            GOV_VIEW_READ, GOV_VIEW_WRITE, FINANCE_PROFIT_DETAIL,
            GOV_ACCOUNT_CREATE, GOV_ACCOUNT_EDIT, GOV_ACCOUNT_DISABLE, GOV_ACCOUNT_ENABLE,
            GOV_ACCOUNT_LOCK, GOV_ACCOUNT_UNLOCK, GOV_ACCOUNT_RESET_PWD, GOV_ACCOUNT_FORCE_PWD,
            GOV_ACCOUNT_HANDOVER, GOV_ACCOUNT_DETAIL, GOV_ACCOUNT_MFA,
            SAAS_TENANT_PAGE, SAAS_TENANT_DETAIL, SAAS_TENANT_STATUS, SAAS_TENANT_EXPORT,
            SAAS_TENANT_CANCEL_CHECK, SAAS_TENANT_DEGRADE_READ, SAAS_TENANT_DEGRADE_APPLY,
            SAAS_TENANT_SIGNOVER_CREATE, SAAS_TENANT_SIGNOVER_COMPLETE,
            SAAS_TENANT_SIGNOVER_LIST, SAAS_TENANT_SIGNOVER_CLEAR,
            SAAS_BILL_PAGE, SAAS_BILL_DETAIL, SAAS_BILL_EXPORT,
            SAAS_RENEWAL_PAGE, SAAS_RENEWAL_DETAIL, SAAS_RENEWAL_EXPORT,
            EXPORT_TASK_READ, EXPORT_TASK_DOWNLOAD,
            SP_MERCHANT_READ, SP_MERCHANT_DETAIL, SP_MERCHANT_APPLY, SP_SOURCE_READ,
            SP_SOURCE_DETAIL, SP_AGENT_READ, SP_AGENT_CREATE, SP_AGENT_STATUS, SP_PROFILE_SELF_READ, SP_PROFILE_UPDATE,
            SP_MERCHANT_REVIEW, SP_MERCHANT_CHANGE, SP_PROMOTER_READ, SP_PROMOTER_CREATE,
            SP_PROMOTER_STATUS, SP_PROMOTER_RELATION_READ, SP_PROFILE_SUBMIT,
            SP_HOME_READ, SP_ROUTE_VIEW, SP_PROFIT_READ, SP_PROFIT_DETAIL, SP_SETTLEMENT_READ,
            CHANNEL_CHANNEL_STATUS, SP_PROFILE_REVIEW, MERCHANT_PROFILE_REVIEW,
            MERCHANT_PROFILE_STATUS, MERCHANT_DIRECT_STATUS, MERCHANT_DIRECT_WRITE,
            MERCHANT_SP_REVIEW, SAAS_TENANT_CLOSE, SAAS_TENANT_UPDATE, SAAS_TENANT_DELETE,
            CHANNEL_CHANNEL_EXPORT, CHANNEL_SOURCE_EXPORT, SP_PROFILE_EXPORT,
            MERCHANT_PROFILE_EXPORT, MERCHANT_DIRECT_EXPORT,
            DM_HOME_READ, DM_TRADE_READ, DM_TRADE_DETAIL, DM_SETTLEMENT_READ,
            DM_SETTLEMENT_DETAIL, DM_APP_READ, DM_APP_CREATE, DM_APP_ROTATE,
            DM_PROFILE_READ, DM_PROFILE_UPDATE, DM_REFUND_APPLY, DM_PROFILE_SUBMIT,
            MCH_TRADE_EXPORT, MCH_SETTLEMENT_DOWNLOAD, MCH_EXPORT_TASK_READ, MCH_EXPORT_TASK_DOWNLOAD,
            MCH_REFUND_READ, MCH_REFUND_DETAIL, MCH_REFUND_APPLY, MCH_RECON_READ,
            MCH_RECON_DETAIL, MCH_STORE_READ, MCH_STORE_WRITE, MCH_TERMINAL_READ,
            MCH_TERMINAL_WRITE, MCH_APP_READ, MCH_APP_WRITE, MCH_STAFF_READ,
            MCH_TICKET_READ, MCH_TICKET_DETAIL, MCH_TICKET_CREATE, MCH_TICKET_REPLY,
            MCH_ANNOUNCEMENT_READ,
            MCH_REFUND_APPROVE, MCH_REFUND_EXECUTE, MCH_RECON_DOWNLOAD, MCH_STORE_STATUS,
            MCH_TERMINAL_UNBIND, MCH_APP_ROTATE, MCH_APP_STATUS, MCH_STAFF_CREATE,
            MCH_STAFF_ROLE, MCH_STAFF_STATUS, MCH_APPLY_READ, MCH_APPLY_WRITE,
            MCH_RISK_READ, SP_STAFF_READ, SP_STAFF_CREATE, SP_STAFF_ROLE, SP_STAFF_STATUS,
            SP_QUALIFICATION_READ, SP_CHANNELAUTH_READ,
            MCH_ENTITY_READ, MCH_ENTITY_WRITE,
            MCH_HOME_READ, MCH_TRADE_READ, MCH_TRADE_DETAIL, MCH_SETTLEMENT_READ,
            MCH_SETTLEMENT_DETAIL, MCH_INVOICE_READ, MCH_INVOICE_DETAIL, MCH_INVOICE_APPLY,
            MCH_PROFILE_READ, MCH_PROFILE_UPDATE,
            SP_SETTLEMENT_DETAIL, SP_INVOICE_READ, SP_INVOICE_DETAIL, SP_INVOICE_APPLY,
            SP_TICKET_READ, SP_TICKET_DETAIL, SP_TICKET_CREATE, SP_TICKET_REPLY,
            SP_ANNOUNCEMENT_READ,
            CHANNEL_ALLOCATION_READ, CHANNEL_ALLOCATION_BY_MERCHANT, CHANNEL_ALLOCATION_GRANT,
            CHANNEL_ALLOCATION_REVOKE, CHANNEL_ALLOCATION_QUOTA, CHANNEL_ALLOCATION_QUOTA_READ,
            GOV_APPROVAL_ESCALATE, GOV_APPROVAL_CREATE,
            GOV_AUDIT_LOG_CHANNELREAD, GOV_AUDIT_LOG_SECURITYREAD,
            ROUTE_GRAY_READ, ROUTE_GRAY_LIST, ROUTE_GRAY_START, ROUTE_GRAY_PROMOTE,
            ROUTE_GRAY_ROLLBACK,
            SETTLE_ACCOUNT_READ, SETTLE_ACCOUNT_WRITE, SETTLE_ACCOUNT_REVIEW,
            FINANCE_SETTLE_UNASSIGNEDREAD,
            FINANCE_SPLITRECEIVER_WRITE, FINANCE_SPLITRECEIVER_READ,
            FINANCE_WITHDRAW_WRITE, FINANCE_WITHDRAW_READ,
            CHANNEL_PROVIDER_READ, CHANNEL_PROVIDER_DETAIL));

    private PermissionCodes() {
    }
}
