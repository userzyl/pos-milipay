package com.pay.milipay.identity.controller.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.identity.service.MenuConfigService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** 平台模板隔离与跨租户拒绝（§3.9、§3.13.2；跨租户 403）。 */
class MenuAdminControllerTest {

    private final MenuConfigService service = mock(MenuConfigService.class);
    private final MenuAdminController controller = new MenuAdminController(service);

    @AfterEach
    void clear() {
        SecurityContext.clear();
    }

    @Test
    void tenantScopeCannotReadPlatformTemplateMenus() {
        SecurityContext.set(claims(DataScope.MERCHANT, "t1", List.of("MCH_ADMIN")));

        assertThatThrownBy(() -> controller.tree("op"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仅平台账号");
    }

    @Test
    void tenantScopeIgnoresRequestedTenantAndUsesTokenTenant() {
        SecurityContext.set(claims(DataScope.SERVICE_PROVIDER, "sp-tenant", List.of("SP_ADMIN")));
        when(service.roleMenus("sp-tenant", "SP_ADMIN")).thenReturn(List.of("sp.workbench"));

        controller.roleMenus("SP_ADMIN", "another-tenant");

        verify(service).roleMenus("sp-tenant", "SP_ADMIN");
    }

    @Test
    void platformMustSpecifyTenantForRoleMenuOperations() {
        SecurityContext.set(claims(DataScope.PLATFORM, "0", List.of("ADMIN")));

        assertThatThrownBy(() -> controller.roleMenus("ADMIN", null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("tenant_id");
    }

    @Test
    void deleteMenuRejectsMissingCodeAndDelegates() {
        SecurityContext.set(claims(DataScope.PLATFORM, "0", List.of("ADMIN")));

        assertThatThrownBy(() -> controller.deleteMenu(null))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> controller.deleteMenu(new MenuAdminController.MenuDeleteRequest("")))
                .isInstanceOf(BizException.class);

        when(service.deleteMenu("op.test", "acc-1")).thenReturn(java.util.Map.of("deleted", true));
        assertThat(controller.deleteMenu(new MenuAdminController.MenuDeleteRequest("op.test")).data())
                .isEqualTo(java.util.Map.of("deleted", true));
        verify(service).deleteMenu("op.test", "acc-1");
    }

    private static TokenClaims claims(DataScope scope, String tenantId, List<String> roles) {
        return new TokenClaims("acc-1", tenantId, "0", roles,
                List.of("gov.menu.read", "gov.menu.grant"), scope, "MGMT", "INDIRECT",
                0, 9_999_999_999L, 1, "session-1", false, false);
    }
}
