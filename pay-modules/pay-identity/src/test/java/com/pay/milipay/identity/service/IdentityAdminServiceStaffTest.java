package com.pay.milipay.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.identity.mapper.IdentityMapper;
import com.pay.milipay.identity.service.impl.IdentityAdminServiceImpl;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

/** B4B-P2-6：员工新增/改角色/停用落 sys_user/user_role。 */
class IdentityAdminServiceStaffTest {

    private final IdentityMapper mapper = mock(IdentityMapper.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final IdentityAdminService service = new IdentityAdminServiceImpl(mapper, encoder);

    @Test
    void createStaffBindsRoleAndReturnsUser() {
        when(mapper.findRoleId("t1", "MCH_ADMIN")).thenReturn(2L);
        when(encoder.encode(any())).thenReturn("{bcrypt}hash");
        when(mapper.findStaff(any(), any())).thenReturn(Map.of("userNo", "U2"));

        Map<String, Object> created = service.createStaff("t1", "staff1", "MCH_ADMIN", "U1");

        assertThat(created).containsEntry("userNo", "U2");
        verify(mapper).insertStaff(any(), any(), any(), any());
        verify(mapper).insertUserRole(any(), any(), any(), any());
    }

    @Test
    void roleAndStatusActionsUpdateExistingUser() {
        when(mapper.findRoleId("t1", "MCH_ADMIN")).thenReturn(2L);
        when(mapper.findStaff("t1", "U2")).thenReturn(Map.of("userNo", "U2"));
        when(mapper.updateStaffStatus("t1", "U2", "DISABLED")).thenReturn(1);

        service.updateStaffRole("t1", "U2", "MCH_ADMIN", "U1");
        service.updateStaffStatus("t1", "U2", "DISABLED");

        verify(mapper).deleteUserRoles("t1", "U2");
        verify(mapper).insertUserRole("t1", "U2", 2L, "U1");
        verify(mapper).updateStaffStatus("t1", "U2", "DISABLED");
    }
}
