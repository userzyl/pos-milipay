package com.pay.milipay.isolation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.context.TenantContext;
import com.pay.milipay.isolation.context.TenantPrincipal;
import com.pay.milipay.isolation.sql.IsolationViolationException;
import com.pay.milipay.isolation.sql.TenantSqlGuard;
import com.pay.milipay.isolation.table.TableRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TenantSqlGuardTest {

    private final TenantSqlGuard guard = new TenantSqlGuard();

    private TenantPrincipal merchant() {
        return new TenantPrincipal("M0001", "SP0001", DataScope.MERCHANT, "MCH", "u1");
    }

    private TenantPrincipal provider() {
        return new TenantPrincipal("SP0001", "SP0001", DataScope.SERVICE_PROVIDER, "PARTNER", "u2");
    }

    private TenantPrincipal direct() {
        return new TenantPrincipal("D0001", "0", DataScope.DIRECT_MERCHANT, "DM", "u3");
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    void tenant_query_with_predicate_passes() {
        var result = guard.check("select id from pay_order where tenant_id = ?", merchant());
        assertThat(result.tables()).containsExactly("pay_order");
        assertThat(result.platformScoped()).isFalse();
    }

    @Test
    void tenant_query_without_predicate_is_rejected() {
        assertThatThrownBy(() -> guard.check("select id from pay_order", merchant()))
                .isInstanceOf(IsolationViolationException.class)
                .hasMessageContaining("tenant_id");
    }

    @Test
    void no_context_on_tenant_table_is_rejected() {
        assertThatThrownBy(() -> guard.check("select id from pay_order where tenant_id = ?", null))
                .isInstanceOf(IsolationViolationException.class)
                .hasMessageContaining("70300004");
    }

    @Test
    void platform_scope_is_explicitly_flagged() {
        var result = guard.check("select id from pay_order", TenantPrincipal.platform("ops"));
        assertThat(result.platformScoped()).isTrue();
    }

    @Test
    void tenant_cannot_write_shared_config() {
        assertThatThrownBy(() -> guard.check("update channel set status = 'X'", merchant()))
                .isInstanceOf(IsolationViolationException.class);
        var read = guard.check("select id from channel", merchant());
        assertThat(read.tables()).containsExactly("channel");
    }

    @Test
    void tenant_cannot_access_platform_ops_table() {
        assertThatThrownBy(() -> guard.check("select id from approval_order", merchant()))
                .isInstanceOf(IsolationViolationException.class);
        assertThat(guard.check("select id from approval_order", TenantPrincipal.platform("ops")).tables())
                .containsExactly("approval_order");
    }

    @Test
    void resource_owned_requires_owner_column() {
        assertThatThrownBy(() -> guard.check("select id from source where tenant_id = ?", provider()))
                .isInstanceOf(IsolationViolationException.class)
                .hasMessageContaining("owner_tenant_id");
        assertThat(guard.check("select id from source where owner_tenant_id = ?", provider()).tables())
                .containsExactly("source");
    }

    @Test
    void global_fact_is_visible_to_all_tenants() {
        assertThat(guard.check("select id from risk_list where code = ?", merchant()).tables())
                .containsExactly("risk_list");
    }

    @Test
    void service_provider_query_needs_both_tenant_and_sp() {
        assertThatThrownBy(() -> guard.check("select id from mch_profile where tenant_id = ?", provider()))
                .isInstanceOf(IsolationViolationException.class)
                .hasMessageContaining("sp_no");
        assertThat(guard.check(
                "select id from mch_profile where tenant_id = ? or sp_no = ?", provider()).tables())
                .containsExactly("mch_profile");
    }

    @Test
    void direct_merchant_must_pin_sp_zero() {
        assertThatThrownBy(() -> guard.check(
                "select id from pay_order where tenant_id = ? and sp_no = ?", direct()))
                .isInstanceOf(IsolationViolationException.class)
                .hasMessageContaining("sp_no='0'");
        assertThat(guard.check(
                "select id from pay_order where tenant_id = ? and sp_no = '0'", direct()).tables())
                .containsExactly("pay_order");
    }

    @Test
    void append_only_tables_reject_update_and_delete() {
        assertThatThrownBy(() -> guard.check(
                "update pay_order_trace set status = 'X' where tenant_id = ?", merchant()))
                .isInstanceOf(IsolationViolationException.class)
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> guard.check(
                "delete from account_flow where tenant_id = ?", merchant()))
                .isInstanceOf(IsolationViolationException.class)
                .hasMessageContaining("append-only");
        assertThat(guard.check("select id from pay_order_trace where tenant_id = ?", merchant()).tables())
                .containsExactly("pay_order_trace");
    }

    @Test
    void insert_requires_tenant_column() {
        assertThatThrownBy(() -> guard.check(
                "insert into pay_order (id, amount) values (?, ?)", merchant()))
                .isInstanceOf(IsolationViolationException.class)
                .hasMessageContaining("insert without tenant_id");
        assertThat(guard.check(
                "insert into pay_order (id, tenant_id, amount) values (?, ?, ?)", merchant()).tables())
                .containsExactly("pay_order");
    }

    @Test
    void unregistered_table_is_fail_closed() {
        assertThatThrownBy(() -> guard.check("select id from unknown_table where tenant_id = ?", merchant()))
                .isInstanceOf(IsolationViolationException.class)
                .hasMessageContaining("unregistered table");
    }

    @Test
    void registry_is_not_empty() {
        // 159 基线 + V72 dual_confirmation（P0-A）+ V97 query_schedule（P0-A）
        // + V103 channel_api_log / security_event_log（S09 日志中心，均 PLATFORM_OPS）
        // + V105 withdraw_order（S07 提现单，RESOURCE_OWNED）
        // + V17/V18 merchant_qualification / direct_agreement_history（S04，TENANT_PRIVATE）
        // + V19 source_status_log / source_migration（§4.10.2/§4.8，PLATFORM_OPS）
        // + V27/V28 sys_menu / role_menu / sys_dept / sys_post / sys_user_post（组织与菜单）
        assertThat(TableRegistry.size()).isEqualTo(174);
    }

    /**
     * P0-A：dual_confirmation（V72，M07）按 PLATFORM_OPS 登记。
     * 表无 tenant_id 列，五条调用链全部是平台管理端入口；租户主体访问必须拒绝。
     */
    @Test
    void dual_confirmation_platform_select_insert_update_pass_and_tenant_blocked() {
        TenantPrincipal ops = TenantPrincipal.platform("ops");
        assertThat(guard.check("select id from dual_confirmation where id = ?", ops).tables())
                .containsExactly("dual_confirmation");
        assertThat(guard.check("insert into dual_confirmation (scene, biz_key, initiator) "
                + "values (?, ?, ?)", ops).tables()).containsExactly("dual_confirmation");
        assertThat(guard.check("update dual_confirmation set status = 'APPROVED' where id = ?",
                ops).tables()).containsExactly("dual_confirmation");
        assertThatThrownBy(() -> guard.check(
                "select id from dual_confirmation where id = ?", merchant()))
                .isInstanceOf(IsolationViolationException.class)
                .hasMessageContaining("platform-only table");
    }

    /**
     * P0-A：query_schedule（V97，S06）按 TENANT_PRIVATE 登记。
     * 表有 tenant_id（uk_1=tenant_id+pay_no），代表 SQL 与 QueryScheduleMapper.xml 一致。
     */
    @Test
    void query_schedule_tenant_sql_requires_tenant_predicate_and_platform_job_passes() {
        // 带租户谓词的 SELECT/INSERT/UPDATE（与 QueryScheduleMapper.xml 同形）在商户主体下放行
        assertThat(guard.check("SELECT * FROM query_schedule WHERE tenant_id = ? AND pay_no = ? "
                + "LIMIT 1", merchant()).tables()).containsExactly("query_schedule");
        assertThat(guard.check("INSERT INTO query_schedule (tenant_id, pay_no, scene_kind, "
                + "attempt_no, stage, next_query_at, exhausted) VALUES (?, ?, ?, ?, ?, ?, ?)",
                merchant()).tables()).containsExactly("query_schedule");
        assertThat(guard.check("UPDATE query_schedule SET stage = ? WHERE tenant_id = ? "
                + "AND pay_no = ?", merchant()).tables()).containsExactly("query_schedule");
        // 缺 tenant_id 谓词 → 拒绝
        assertThatThrownBy(() -> guard.check(
                "SELECT * FROM query_schedule WHERE pay_no = ? LIMIT 1", merchant()))
                .isInstanceOf(IsolationViolationException.class)
                .hasMessageContaining("tenant_id");
        assertThatThrownBy(() -> guard.check("INSERT INTO query_schedule (pay_no, stage) "
                + "VALUES (?, ?)", merchant()))
                .isInstanceOf(IsolationViolationException.class)
                .hasMessageContaining("insert without tenant_id");
        assertThatThrownBy(() -> guard.check(
                "UPDATE query_schedule SET stage = ? WHERE pay_no = ?", merchant()))
                .isInstanceOf(IsolationViolationException.class)
                .hasMessageContaining("tenant_id");
        // T-22 执行器以平台任务主体运行（JobExecutionServiceImpl TenantContext.set(platform)）
        assertThat(guard.check("SELECT * FROM query_schedule WHERE next_query_at <= ? "
                + "AND exhausted = 0", TenantPrincipal.platform("SYSTEM")).platformScoped())
                .isTrue();
    }
}
