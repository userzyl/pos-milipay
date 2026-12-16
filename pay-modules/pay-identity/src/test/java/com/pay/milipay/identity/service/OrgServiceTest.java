package com.pay.milipay.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.identity.domain.DataScopePolicy;
import com.pay.milipay.identity.mapper.OrgMapper;
import com.pay.milipay.identity.service.impl.OrgServiceImpl;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** 部门树 / 删除拦截 / 数据域收窄 / 授予子集 / 部门子树筛选（§3.9、§3.11、§5.6.3）。 */
class OrgServiceTest {

    private final OrgMapper mapper = mock(OrgMapper.class);
    private final AccountLifecycleService accountLifecycle = mock(AccountLifecycleService.class);
    private final OrgService service = new OrgServiceImpl(mapper, accountLifecycle);

    @Test
    void deptTreeBuildsNestedChildrenAndKeepsOrphans() {
        when(mapper.findDepts("t1")).thenReturn(List.of(
                dept(1L, null, "总部"),
                dept(2L, 1L, "运营中心"),
                dept(3L, 2L, "运营一组"),
                dept(4L, 99L, "孤儿部门")));

        List<Map<String, Object>> tree = service.deptTree("t1");

        assertThat(tree).extracting(node -> node.get("name"))
                .containsExactlyInAnyOrder("总部", "孤儿部门");
        Map<String, Object> root = tree.stream()
                .filter(node -> "总部".equals(node.get("name"))).findFirst().orElseThrow();
        assertThat(children(root)).extracting(node -> node.get("name"))
                .containsExactly("运营中心");
    }

    @Test
    void deleteDeptRejectsChildrenAndUsers() {
        when(mapper.findDept("t1", 1L)).thenReturn(dept(1L, null, "总部"));
        when(mapper.countChildDepts("t1", 1L)).thenReturn(1L);

        assertThatThrownBy(() -> service.deleteDept(1L, "t1", "acc"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("子部门");
        verify(mapper, never()).softDeleteDept(anyString(), any(), anyString());

        when(mapper.countChildDepts("t1", 1L)).thenReturn(0L);
        when(mapper.countUsersByDept("t1", 1L)).thenReturn(2L);
        assertThatThrownBy(() -> service.deleteDept(1L, "t1", "acc"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("2 个账号");
        verify(mapper, never()).softDeleteDept(anyString(), any(), anyString());
    }

    @Test
    void deleteDeptMarksLogicalDeleteWhenEmpty() {
        when(mapper.findDept("t1", 1L)).thenReturn(dept(1L, null, "总部"));
        when(mapper.countChildDepts("t1", 1L)).thenReturn(0L);
        when(mapper.countUsersByDept("t1", 1L)).thenReturn(0L);

        Map<String, Object> result = service.deleteDept(1L, "t1", "acc");

        verify(mapper).softDeleteDept("t1", 1L, "acc");
        assertThat(result.get("deleted")).isEqualTo(true);
    }

    @Test
    void postCodeMustBeUniqueInTenant() {
        when(mapper.countPostCode("t1", "OPS", null)).thenReturn(1L);

        assertThatThrownBy(() -> service.createPost(
                new OrgService.PostCommand(null, "t1", "OPS", "运营", 10, "ACTIVE"), "acc"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已存在");
        verify(mapper, never()).insertPost(any());
    }

    @Test
    void dataScopeCannotWidenBeyondOperator() {
        assertThatThrownBy(() -> service.createUser(new OrgService.UserCreateCommand(
                "t1", "MCH", "t1", "mch.op", "运营", null, null, List.of(), List.of("MCH_ADMIN"),
                "PLATFORM", "MERCHANT", List.of(), "acc")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不能授予");
        verify(accountLifecycle, never()).create(any());
    }

    @Test
    void userCreationRejectsRolePermissionsOutsideGrantor() {
        when(mapper.findRolesByCodes("t1", List.of("MCH_ADMIN")))
                .thenReturn(List.of(role(7L, "MCH_ADMIN")));
        when(mapper.findRolePermissionsByCodes("t1", List.of("MCH_ADMIN")))
                .thenReturn(List.of("merchant.profile.write"));

        assertThatThrownBy(() -> service.createUser(new OrgService.UserCreateCommand(
                "t1", "MCH", "t1", "mch.op", "运营", null, null, List.of(), List.of("MCH_ADMIN"),
                "MERCHANT", "MERCHANT", List.of("merchant.profile.read"), "acc")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("越权授予");
        verify(accountLifecycle, never()).create(any());
    }

    @Test
    void assignRolesDoesNotDeleteWhenSubsetCheckFails() {
        when(mapper.findUser("t1", "U1")).thenReturn(user("U1"));
        when(mapper.findRolesByCodes("t1", List.of("MCH_ADMIN")))
                .thenReturn(List.of(role(7L, "MCH_ADMIN")));
        when(mapper.findRolePermissionsByCodes("t1", List.of("MCH_ADMIN")))
                .thenReturn(List.of("trade.refund.create", "trade.refund.write"));

        assertThatThrownBy(() -> service.assignRoles(new OrgService.RoleAssignCommand(
                "t1", "U1", List.of("MCH_ADMIN"), List.of("trade.refund.create"), "acc")))
                .isInstanceOf(BizException.class);
        verify(mapper, never()).deleteUserRoles(anyString(), anyString());
    }

    @Test
    void userQueryExpandsSelectedDeptToSubtree() {
        when(mapper.findDepts("t1")).thenReturn(List.of(
                dept(1L, null, "总部"), dept(2L, 1L, "运营中心"), dept(3L, 2L, "运营一组"),
                dept(4L, null, "财务中心")));
        when(mapper.countUsers(any())).thenReturn(1L);
        when(mapper.findUsers(any())).thenReturn(List.of(user("U1")));

        service.users(new OrgService.UserQuery("t1", 1L, null, null, null, 1, 20));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(mapper).findUsers(captor.capture());
        @SuppressWarnings("unchecked")
        List<Long> deptIds = (List<Long>) captor.getValue().get("deptIds");
        assertThat(deptIds).containsExactlyInAnyOrder(1L, 2L, 3L);
    }

    @Test
    void roleDataScopeCannotWidenBeyondGrantor() {
        when(mapper.findRoleByCode("t1", "MCH_ADMIN")).thenReturn(role(7L, "MCH_ADMIN"));

        assertThatThrownBy(() -> service.saveRoleDataScope("t1", "MCH_ADMIN", "PLATFORM",
                "MERCHANT", "acc"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不能授予");
        verify(mapper, never()).upsertRoleScope(anyString(), any(), anyString(), anyString(), any());
    }

    @Test
    void dataScopePolicyAllowsNarrowingWithinSameSubject() {
        assertThat(DataScopePolicy.assertAssignable("SERVICE_PROVIDER", "MERCHANT"))
                .isEqualTo("MERCHANT");
        assertThat(DataScopePolicy.assertAssignable("MERCHANT", "DEPT")).isEqualTo("DEPT");
        assertThatThrownBy(() -> DataScopePolicy.assertAssignable("DIRECT_MERCHANT", "MERCHANT"))
                .isInstanceOf(BizException.class);
    }

    private static Map<String, Object> dept(long id, Long parentId, String name) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", id);
        row.put("parent_id", parentId);
        row.put("name", name);
        row.put("leader", null);
        row.put("sort_no", (int) id);
        row.put("status", "ACTIVE");
        row.put("user_count", 0);
        row.put("tenant_id", "t1");
        return row;
    }

    private static Map<String, Object> user(String userNo) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("user_no", userNo);
        row.put("login_name", "login-" + userNo);
        row.put("tenant_id", "t1");
        row.put("data_scope", "MERCHANT");
        row.put("status", "ACTIVE");
        return row;
    }

    private static Map<String, Object> role(long roleId, String roleCode) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("role_id", roleId);
        row.put("role_code", roleCode);
        row.put("role_name", roleCode);
        row.put("status", "ACTIVE");
        row.put("owner_type", "MCH");
        return row;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> children(Map<String, Object> node) {
        return (List<Map<String, Object>>) node.get("children");
    }
}
