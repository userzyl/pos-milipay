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
                "kyc", "beneficial_owner", "merchant_risk_assessment",
                "store", "terminal", "qr_code", "applyment", "webhook_endpoint", "webhook_delivery",
                "direct_profile", "cashier_session", "rate_confirm_doc", "merchant_limit", "mch_change",
                "sp_profile", "sp_contract", "sp_deposit", "settlement_account",
                // V88（P-D1）：商户×渠道×号源映射台账，随商户数据归属
                "channel_merchant_mapping",
                // V90（F15 阶段 2）：支付宝授权请求
                "channel_auth_request",
                // V93（S07）：划付回单核对
                "payout_receipt",
                // V105（S07）：提现单，行随商户数据归属租户
                "withdraw_order",
                "agent_relation", "promoter", "promoter_relation", "profit_rule",
                "risk_rule", "risk_hit", "risk_inspection", "aml_report", "legal_hold",
                "judicial_assist", "disposition_record", "evidence_package",
                "ticket", "user_session", "user_device", "identity_code", "data_scope_rule",
                "sms_code", "view_as_log", "act_as_request", "tenant_lease", "tenant_lifecycle",
                "sys_user", "role", "permission_code", "role_permission", "user_role",
                // V27/V28：菜单定义、角色-菜单授权、组织架构与账号-岗位关联。
                // 五张表都有 tenant_id，行随租户归属；平台模板用 tenant_id=0。
                "sys_menu", "role_menu", "sys_dept", "sys_post", "sys_user_post",
                "deactivate_order", "deactivate_order_item", "ticket_message",
                // V97（S06）：按单查单梯度计划，行随支付单归属租户（uk_1=tenant_id+pay_no）；
                // XML 查询/更新均带 tenant_id 谓词，INSERT 列含 tenant_id；
                // 当前唯一调用链 T-22（TradeQueryJobExecutor → queryPending）在平台任务主体下运行。
                "query_schedule",
                // V58（B-13/B-14/B-15）：账号生命周期、密码历史、失败计数、开通补偿
                "password_history", "login_fail_counter", "provision_retry",
                // V59/V60（B-20）：停机档位、升降档流水、转签单
                "tenant_degrade_level", "tenant_degrade_log", "tenant_signover",
                // tenant V11/V12（B-29/B-30）：白标、域名绑定、营销活动与发放
                "tenant_white_label", "tenant_domain_binding", "promo_campaign", "promo_grant",
                // tenant V17/V18（S04）：商户资质台账（§6.12.1 一证一档，uk_1 含 tenant_id）
                // 与直连签约版本台账（§7.1.3，idx_1 含 tenant_id）——均有 tenant_id 列，
                // 行随商户数据归属租户。
                "merchant_qualification", "direct_agreement_history");

        register(TableClass.SHARED_READONLY,
                "channel", "channel_capability", "channel_status_map", "channel_api_config", "category",
                "dict_type", "dict_item", "source_scene", "open_api_version",
                "route_rule", "route_weight", "degrade_switch", "sys_config", "config_item",
                "saas_plan", "data_classification", "announcement",
                "risk_level", "api_quota",
                // V109（S12 / §9.12）：L0 通道商主档，平台域只读主数据（channel.upstream_code 指向它）
                "channel_provider");

        register(TableClass.PLATFORM_OPS,
                "approval_order", "approval_node", "job_record", "job_shard", "alert_record",
                "release_record", "export_task", "export_audit", "op_log", "access_log",
                "login_log", "act_as_log", "destroy_record", "purge_progress",
                "tenant_schema_version", "config_version", "limit_policy",
                "saas_subscription", "saas_usage", "saas_bill", "saas_entitlement",
                "rpt_trade_daily", "rpt_profit_daily", "rpt_recon_daily",
                "rpt_tenant_daily", "rpt_source_health",
                "job_definition",
                // V64（B-25）：路由灰度是平台运维动作
                "route_gray_release",
                // V72（M07）：双人确认台账。表无 tenant_id 列（按 id/scene+biz_key 定位），
                // 发起/确认/断言五条调用链（DualConfirmationController、ReconAdminController、
                // ChannelMerchantMappingAdminController、SettleAccountAdminController、
                // JobAdminController）全部 requirePlatform()，主体恒为平台域 → C 类；
                // 租户主体访问按"platform-only table"拒绝。
                "dual_confirmation",
                // V103（S09 / §15.6.1）：渠道交互日志与安全事件日志。平台域日志表（无 tenant_id，
                // 由平台主体写入/检索，查询走日志中心 category=CHANNEL_API / SECURITY）。
                "channel_api_log", "security_event_log",
                // V19（§4.10.2/§4.8）：号源状态流转记录与迁移单。只由平台渠道运营写/读
                // （状态变更与迁移审批均 requirePlatform），无租户主体访问 → 平台运维类 C。
                "source_status_log", "source_migration");

        register(TableClass.RESOURCE_OWNED,
                "source", "source_capacity", "source_appid", "source_param",
                "source_health", "cost_version", "channel_maintain_window", "source_credential",
                // V63（B-24）：号源分配依附号源归属，同属资源域
                "source_allocation", "source_reserve_pool", "source_allocation_snapshot");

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
