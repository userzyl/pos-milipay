package com.pay.milipay.identity;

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
    public static final String FINANCE_PAYOUT_SUBMIT = "finance.payout.submit";
    public static final String FINANCE_PAYOUT_REVIEW = "finance.payout.review";
    public static final String FINANCE_ADJUST_CREATE = "finance.adjust.create";
    public static final String FINANCE_ADJUST_REVIEW = "finance.adjust.review";
    public static final String FINANCE_PROFIT_READ = "finance.profit.read";
    public static final String FINANCE_INVOICE_WRITE = "finance.invoice.write";
    public static final String FINANCE_RECON_READ = "finance.recon.read";
    public static final String RISK_RULE_READ = "risk.rule.read";
    public static final String RISK_RULE_UPDATE = "risk.rule.update";
    public static final String RISK_LIST_READ = "risk.list.read";
    public static final String CHANNEL_SOURCE_READ = "channel.source.read";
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
    public static final String SAAS_PLAN_READ = "saas.plan.read";
    public static final String SAAS_TENANT_READ = "saas.tenant.read";
    public static final String SAAS_BILL_READ = "saas.bill.read";
    public static final String SAAS_RENEWAL_READ = "saas.renewal.read";
    public static final String TICKET_WRITE = "ticket.write";
    public static final String SP_PROFILE_WRITE = "sp.profile.write";

    public static final Set<String> ALL = Set.copyOf(List.of(
            TRADE_PAYMENT_CREATE, TRADE_ORDER_READ, TRADE_REFUND_CREATE, TRADE_REFUND_READ,
            TRADE_REFUND_WRITE, TRADE_ABNORMAL_WRITE,
            FINANCE_SETTLEMENT_READ, FINANCE_SETTLEMENT_CONFIRM, FINANCE_PAYOUT_SUBMIT,
            FINANCE_PAYOUT_REVIEW, FINANCE_ADJUST_CREATE, FINANCE_ADJUST_REVIEW,
            FINANCE_PROFIT_READ, FINANCE_INVOICE_WRITE, FINANCE_RECON_READ,
            RISK_RULE_READ, RISK_RULE_UPDATE, RISK_LIST_READ,
            CHANNEL_SOURCE_READ, CHANNEL_ACCOUNT_ONLINE, CHANNEL_COST_READ,
            MERCHANT_PROFILE_READ, MERCHANT_PROFILE_WRITE, MERCHANT_FEE_UPDATE,
            MERCHANT_APP_KEY_RESET, MERCHANT_APP_WRITE, MERCHANT_STORE_WRITE,
            MERCHANT_TERMINAL_WRITE, MERCHANT_STAFF_WRITE, MERCHANT_AGENT_WRITE,
            ROUTE_DECISION_READ, ROUTE_RULE_WRITE,
            GOV_CONFIG_READ, GOV_APPROVAL_WRITE, GOV_ACTAS_APPLY, GOV_ACTAS_APPROVE,
            GOV_AUDIT_EXPORT,
            SAAS_PLAN_READ, SAAS_TENANT_READ, SAAS_BILL_READ, SAAS_RENEWAL_READ,
            TICKET_WRITE, SP_PROFILE_WRITE));

    private PermissionCodes() {
    }
}
