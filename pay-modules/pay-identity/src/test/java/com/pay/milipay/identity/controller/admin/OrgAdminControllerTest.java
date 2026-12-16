package com.pay.milipay.identity.controller.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.identity.service.OrgService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** 租户隔离与数据域权限分离（§3.9、§3.13.2；跨租户 403 同形）。 */
class OrgAdminControllerTest {

    private final OrgService service = mock(OrgService.class);
    private final OrgAdminController controller = new OrgAdminController(service);

    @AfterEach
    void clear() {
        SecurityContext.clear();
    }

    @Test
    void tenantScopeIgnoresRequestedTenantAndUsesTokenTenant() {
        SecurityContext.set(claims(DataScope.MERCHANT, "t1", List.of(PermissionCodes.SYS_DEPT_READ)));
        when(service.deptTree("t1")).thenReturn(List.of());

        controller.deptTree("another-tenant");

        verify(service).deptTree("t1");
    }

    @Test
    void platformScopeDefaultsToZeroWhenTenantMissing() {
        SecurityContext.set(claims(DataScope.PLATFORM, "0", List.of(PermissionCodes.SYS_USER_READ)));
        when(service.users(any())).thenReturn(
                com.pay.milipay.common.api.PageResult.of(List.of(), 0, false));

        controller.users(null, null, null, null, null, 1, 20);

        ArgumentCaptor<OrgService.UserQuery> captor =
                ArgumentCaptor.forClass(OrgService.UserQuery.class);
        verify(service).users(captor.capture());
        assertThat(captor.getValue().tenantId()).isEqualTo("0");
    }

    @Test
    void editWithoutDataScopePermissionCannotChangeScope() {
        SecurityContext.set(claims(DataScope.MERCHANT, "t1", List.of(PermissionCodes.SYS_USER_EDIT)));

        controller.updateUser(new OrgAdminController.UserEditRequest(
                "t1", "U1", "张三", 10L, "PLATFORM"));

        ArgumentCaptor<OrgService.UserEditCommand> captor =
                ArgumentCaptor.forClass(OrgService.UserEditCommand.class);
        verify(service).updateUser(captor.capture());
        assertThat(captor.getValue().dataScope()).isNull();
        assertThat(captor.getValue().operatorScope()).isEqualTo("MERCHANT");
    }

    @Test
    void editWithDataScopePermissionPassesRequestedScope() {
        SecurityContext.set(claims(DataScope.SERVICE_PROVIDER, "sp1",
                List.of(PermissionCodes.SYS_USER_EDIT, PermissionCodes.SYS_USER_DATA_SCOPE)));

        controller.updateUser(new OrgAdminController.UserEditRequest(
                "sp1", "U1", "张三", 10L, "MERCHANT"));

        ArgumentCaptor<OrgService.UserEditCommand> captor =
                ArgumentCaptor.forClass(OrgService.UserEditCommand.class);
        verify(service).updateUser(captor.capture());
        assertThat(captor.getValue().dataScope()).isEqualTo("MERCHANT");
    }

    private static TokenClaims claims(DataScope scope, String tenantId, List<String> permissions) {
        return new TokenClaims("acc-1", tenantId, "0", List.of("ADMIN"), permissions, scope,
                "MGMT", "INDIRECT", 0, 9_999_999_999L, 1, "session-1", false, false);
    }
}
