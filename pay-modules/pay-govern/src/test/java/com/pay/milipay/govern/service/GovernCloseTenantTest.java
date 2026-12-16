package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.repository.ApprovalOrderRepository;
import com.pay.milipay.govern.repository.ConfigItemRepository;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.SaasBillRepository;
import com.pay.milipay.govern.repository.SaasEntitlementRepository;
import com.pay.milipay.govern.repository.SaasPlanRepository;
import com.pay.milipay.govern.repository.SaasSubscriptionRepository;
import com.pay.milipay.govern.repository.TenantLifecycleRepository;
import com.pay.milipay.govern.repository.model.ApprovalOrderPO;
import com.pay.milipay.govern.repository.model.TenantLifecyclePO;
import com.pay.milipay.govern.service.impl.GovernQueryServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * B6B-P3-3：租户注销必须引用同租户、APPROVED、biz_type=DESTROY 的审批单，
 * 成功后消费审批单（EXECUTED），不得滞留 APPROVED。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GovernCloseTenantTest {

    @Mock private ApprovalOrderRepository approvalMapper;
    @Mock private ApprovalService approvalService;
    @Mock private ConfigItemRepository configMapper;
    @Mock private SaasPlanRepository planMapper;
    @Mock private SaasEntitlementRepository entitlementMapper;
    @Mock private TenantLifecycleRepository lifecycleMapper;
    @Mock private SaasBillRepository billMapper;
    @Mock private SaasSubscriptionRepository subscriptionMapper;

    private GovernQueryService service() {
        return new GovernQueryServiceImpl(approvalMapper, approvalService, configMapper, planMapper,
                entitlementMapper, lifecycleMapper, billMapper, subscriptionMapper);
    }

    @org.junit.jupiter.api.Test
    void create_tenant_starts_in_trial() {
        TenantLifecyclePO po = service().createTenant("T2", "MCH", null, null, "U1");

        assertThat(po.status).isEqualTo("TRIAL");
        assertThat(po.tenantType).isEqualTo("MCH");
        verify(lifecycleMapper).insert(po);
    }

    @org.junit.jupiter.api.Test
    void create_duplicate_tenant_is_rejected() {
        when(lifecycleMapper.selectOne(any())).thenReturn(tenant("TRIAL"));

        assertThatThrownBy(() -> service().createTenant("T1", "MCH", null, null, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("租户已存在");
    }

    private TenantLifecyclePO tenant(String status) {
        TenantLifecyclePO po = new TenantLifecyclePO();
        po.tenantId = "T1";
        po.status = status;
        return po;
    }

    private ApprovalOrderPO approval(String bizType, String status) {
        ApprovalOrderPO po = new ApprovalOrderPO();
        po.approvalNo = "AP1";
        po.refNo = "T1";
        po.bizType = bizType;
        po.status = status;
        return po;
    }

    private void whenTenant(String status) {
        when(lifecycleMapper.selectOne(any())).thenReturn(tenant(status));
    }

    @Test
    void close_requires_approved_same_ref_approval() {
        whenTenant("ACTIVE");
        when(approvalMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service().closeTenant("T1", "AP1", "U1"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10500002"));

        // 查询必须以 approval_no + ref_no + status=APPROVED 三重约束，错 ref/未通过不会命中。
        ArgumentCaptor<Query> captor = ArgumentCaptor.forClass(Query.class);
        verify(approvalMapper).selectOne(captor.capture());
        String sql = captor.getValue().getSqlSegment();
        assertThat(sql).contains("approval_no").contains("ref_no").contains("status");
        verify(lifecycleMapper, never()).updateById(any());
        verify(approvalService, never()).markExecuted(any());
    }

    @Test
    void close_rejects_wrong_biz_type() {
        whenTenant("ACTIVE");
        when(approvalMapper.selectOne(any())).thenReturn(approval("CANCEL", "APPROVED"));

        assertThatThrownBy(() -> service().closeTenant("T1", "AP1", "U1"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> {
                            assertThat(e.errorCode().code()).isEqualTo("10500002");
                            assertThat(e.getMessage()).contains("类型");
                        });
        verify(lifecycleMapper, never()).updateById(any());
        verify(approvalService, never()).markExecuted(any());
    }

    @Test
    void close_with_destroy_approval_closes_and_marks_executed() {
        TenantLifecyclePO tenant = tenant("ACTIVE");
        when(lifecycleMapper.selectOne(any())).thenReturn(tenant);
        when(approvalMapper.selectOne(any())).thenReturn(approval("DESTROY", "APPROVED"));
        ApprovalOrderPO executed = approval("DESTROY", "APPROVED");
        executed.status = "EXECUTED";
        when(approvalService.markExecuted("AP1")).thenReturn(executed);

        TenantLifecyclePO after = service().closeTenant("T1", "AP1", "U1");

        assertThat(after.status).isEqualTo("CLOSED");
        assertThat(after.closeReason).isEqualTo("APPROVED:AP1");
        verify(lifecycleMapper).updateById(tenant);
        verify(approvalService).markExecuted("AP1");
    }

    @Test
    void already_closed_tenant_is_rejected() {
        whenTenant("CLOSED");

        assertThatThrownBy(() -> service().closeTenant("T1", "AP1", "U1"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10500002"));
        verify(approvalService, never()).markExecuted(any());
    }
}
