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
        assertThat(TableRegistry.size()).isEqualTo(132);
    }
}
