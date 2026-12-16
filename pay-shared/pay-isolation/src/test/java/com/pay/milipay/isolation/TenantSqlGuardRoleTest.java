package com.pay.milipay.isolation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.context.PlatformRole;
import com.pay.milipay.isolation.context.TenantPrincipal;
import com.pay.milipay.isolation.sql.IsolationViolationException;
import com.pay.milipay.isolation.sql.TenantSqlGuard;
import org.junit.jupiter.api.Test;

/**
 * M04：受限平台角色（AUTH_PRELOGIN / CALLBACK）只能访问白名单表；
 * SYSTEM 保持改造前能力（由 {@link TenantSqlGuardTest} 覆盖）。
 */
class TenantSqlGuardRoleTest {

    private final TenantSqlGuard guard = new TenantSqlGuard();

    private static TenantPrincipal callback() {
        return TenantPrincipal.platform(PlatformRole.CALLBACK, "CALLBACK");
    }

    private static TenantPrincipal authPreLogin() {
        return TenantPrincipal.platform(PlatformRole.AUTH_PRELOGIN, "AUTH_PRELOGIN");
    }

    @Test
    void callbackCanInsertCallbackRecord() {
        var result = guard.check(
                "insert into callback_record (callback_no, tenant_id, channel_code) "
                        + "values (?, ?, ?)", callback());
        assertThat(result.tables()).contains("callback_record");
    }

    @Test
    void callbackCanLookupTenantByPayNoWithMarker() {
        var result = guard.check("select tenant_id /* callback_tenant_lookup */ from pay_order "
                + "where pay_no = ?", callback());
        assertThat(result.platformScoped()).isTrue();
    }

    @Test
    void callbackCannotQueryPayOrderWithoutMarker() {
        assertThatThrownBy(() -> guard.check(
                "select id from pay_order where pay_no = ?", callback()))
                .isInstanceOf(IsolationViolationException.class);
    }

    @Test
    void callbackCannotReadUserTable() {
        assertThatThrownBy(() -> guard.check("select id from sys_user", callback()))
                .isInstanceOf(IsolationViolationException.class);
    }

    @Test
    void authPreLoginCanReadLoginTables() {
        assertThat(guard.check("select id from sys_user where id = ?", authPreLogin()).tables())
                .contains("sys_user");
        assertThat(guard.check("select id from user_session where id = ?", authPreLogin()).tables())
                .contains("user_session");
        assertThat(guard.check("insert into login_log (tenant_id, user_id) values (?, ?)",
                authPreLogin()).tables()).contains("login_log");
    }

    @Test
    void authPreLoginCannotReadOrders() {
        assertThatThrownBy(() -> guard.check(
                "select id from pay_order where pay_no = ?", authPreLogin()))
                .isInstanceOf(IsolationViolationException.class);
    }

    @Test
    void authPreLoginCanResolveTenantAndRoles() {
        // 登录链路必需：按 tenant_code 解析租户、查角色/权限、校验短信码
        assertThat(guard.check("select id, status from tenant_lease where tenant_code = ?",
                authPreLogin()).tables()).contains("tenant_lease");
        assertThat(guard.check("select role_id from user_role where user_id = ?",
                authPreLogin()).tables()).contains("user_role");
        assertThat(guard.check("select code from role_permission where role_id = ?",
                authPreLogin()).tables()).contains("role_permission");
        assertThat(guard.check("select code from sms_code where phone = ?",
                authPreLogin()).tables()).contains("sms_code");
    }

    @Test
    void callbackCanReadSourceAndCredentialButNotWrite() {
        // 回调验签前必须先按 sourceNo 定位号源归属与凭证
        assertThat(guard.check("select owner_tenant_id from source where source_no = ?",
                callback()).tables()).contains("source");
        assertThat(guard.check("select id from source_credential where source_no = ?",
                callback()).tables()).contains("source_credential");
        assertThat(guard.check("select id from channel_merchant_mapping where source_no = ?",
                callback()).tables()).contains("channel_merchant_mapping");
        assertThatThrownBy(() -> guard.check(
                "update source_credential set status = 'RETIRED' where source_no = ?",
                callback())).isInstanceOf(IsolationViolationException.class);
    }

    @Test
    void systemRoleKeepsLegacyPlatformAccess() {
        TenantPrincipal system = new TenantPrincipal("0", "0", DataScope.PLATFORM, "MGMT", "ops");
        assertThat(guard.check("select id from pay_order", system).platformScoped()).isTrue();
    }

    @Test
    void runAsSwitchesPrincipalAndRestoresPrevious() {
        TenantPrincipal callback = callback();
        com.pay.milipay.isolation.context.TenantContext.set(callback);
        try {
            TenantPrincipal orderTenant = TenantPrincipal.systemActAs("T0001", DataScope.MERCHANT);
            com.pay.milipay.isolation.context.TenantContext.runAs(orderTenant,
                    () -> assertThat(com.pay.milipay.isolation.context.TenantContext.current())
                            .isEqualTo(orderTenant));
            assertThat(com.pay.milipay.isolation.context.TenantContext.current())
                    .isEqualTo(callback);
        } finally {
            com.pay.milipay.isolation.context.TenantContext.clear();
        }
    }

    @Test
    void orderTenantPrincipalMustStillCarryTenantPredicate() {
        TenantPrincipal orderTenant = TenantPrincipal.systemActAs("T0001", DataScope.MERCHANT);
        assertThat(guard.check("select id from pay_order where tenant_id = ?", orderTenant)
                .platformScoped()).isFalse();
        assertThatThrownBy(() -> guard.check("select id from pay_order", orderTenant))
                .isInstanceOf(IsolationViolationException.class);
    }
}
