package com.pay.milipay.isolation.table;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 表分类登记。未登记表一律 fail-closed，不允许按"无租户字段"推断为共享表。
 *
 * <p>首批登记覆盖 P1-09 验收所需的五类与主要资金/交易表；其余表在 P1-08 表基线评审时
 * 逐表确认后登记，不得在业务模块里自行放行。</p>
 */
public final class TableRegistry {

    private static final Map<String, TableClass> TABLES = new LinkedHashMap<>();

    static {
        register(TableClass.TENANT_PRIVATE,
                "outbox_message", "idempotency_record", "route_decision_log", "quota_usage", "api_log",
                "pay_order", "pay_order_trace", "order_attribution_snapshot", "callback_record",
                "abnormal_order", "refund_order", "refund_order_trace", "dispute_case", "chargeback_case",
                "account", "account_balance", "account_flow", "voucher", "entry",
                "split_order", "split_receiver", "profit_order", "profit_bill",
                "settle_order", "payout_order", "guarantee_flow", "invoice",
                "adjust_order", "recon_batch", "recon_detail", "recon_summary", "recon_diff",
                "recon_file", "price_tax_check",
                "mch_profile", "material_version", "mch_app", "app_secret", "rate_version",
                "store", "terminal", "qr_code", "applyment", "webhook_endpoint", "webhook_delivery",
                "direct_profile", "cashier_session", "rate_confirm_doc", "merchant_limit", "mch_change",
                "sp_profile", "sp_contract", "sp_deposit", "settlement_account",
                "agent_relation", "promoter", "promoter_relation", "profit_rule",
                "risk_rule", "risk_hit", "risk_inspection", "aml_report", "legal_hold",
                "judicial_assist", "disposition_record", "evidence_package",
                "ticket", "user_session", "user_device", "identity_code", "data_scope_rule",
                "sms_code", "view_as_log", "act_as_request", "tenant_lease", "tenant_lifecycle",
                "sys_user", "role", "permission_code", "role_permission", "user_role");

        register(TableClass.SHARED_READONLY,
                "channel", "channel_capability", "channel_status_map", "category",
                "dict_type", "dict_item", "source_scene", "open_api_version",
                "route_rule", "route_weight", "degrade_switch", "sys_config", "config_item",
                "saas_plan", "data_classification", "announcement",
                "risk_level", "api_quota");

        register(TableClass.PLATFORM_OPS,
                "approval_order", "approval_node", "job_record", "job_shard", "alert_record",
                "release_record", "export_task", "export_audit", "op_log", "access_log",
                "login_log", "act_as_log", "destroy_record", "purge_progress",
                "tenant_schema_version", "config_version",
                "saas_subscription", "saas_usage", "saas_bill", "saas_entitlement",
                "rpt_trade_daily", "rpt_profit_daily", "rpt_recon_daily",
                "rpt_tenant_daily", "rpt_source_health");

        register(TableClass.RESOURCE_OWNED,
                "source", "source_capacity", "source_appid", "source_param",
                "source_health", "cost_version", "channel_maintain_window");

        register(TableClass.GLOBAL_FACT, "risk_list");
    }

    private TableRegistry() {
    }

    private static void register(TableClass tableClass, String... names) {
        for (String name : names) {
            TableClass previous = TABLES.put(name, tableClass);
            if (previous != null) {
                throw new IllegalStateException("duplicate table registration: " + name);
            }
        }
    }

    public static Optional<TableClass> classify(String table) {
        if (table == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(TABLES.get(table.toLowerCase()));
    }

    public static TableClass require(String table) {
        return classify(table).orElseThrow(() ->
                new IllegalStateException("unregistered table (fail-closed): " + table));
    }

    public static int size() {
        return TABLES.size();
    }
}
