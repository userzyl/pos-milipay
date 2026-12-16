package com.pay.milipay.govern.service;

import com.pay.milipay.govern.*;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.govern.repository.*;
import com.pay.milipay.govern.repository.model.*;

import com.pay.milipay.govern.service.impl.SaasServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.repository.model.SaasBillPO;
import com.pay.milipay.govern.service.SaasService;
import com.pay.milipay.govern.repository.SaasBillRepository;
import com.pay.milipay.govern.repository.SaasSubscriptionRepository;
import com.pay.milipay.govern.repository.SaasUsageRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SaasServiceTest {

    @Mock private SaasSubscriptionRepository subscriptionMapper;
    @Mock private SaasUsageRepository usageMapper;
    @Mock private SaasBillRepository billMapper;
    @Mock private com.pay.milipay.govern.repository.SaasBillAdjustRepository adjustMapper;
    @Mock private com.pay.milipay.govern.repository.SaasPlanRepository planMapper;

    private SaasService service() {
        return new SaasServiceImpl(subscriptionMapper, usageMapper, billMapper, adjustMapper,
                planMapper);
    }

    /** F11：账期内恰一个 ACTIVE 订阅 + 套餐月价。 */
    private void stubActivePlan(long price) {
        SaasSubscriptionPO sub = new SaasSubscriptionPO();
        sub.tenantId = "T1";
        sub.planNo = "P1";
        sub.status = "ACTIVE";
        sub.startAt = LocalDateTime.of(2026, 1, 1, 0, 0);
        sub.endAt = LocalDateTime.of(2027, 1, 1, 0, 0);
        when(subscriptionMapper.selectList(any())).thenReturn(List.of(sub));
        SaasPlanPO plan = new SaasPlanPO();
        plan.planNo = "P1";
        plan.price = price;
        plan.status = "ACTIVE";
        when(planMapper.selectOne(any())).thenReturn(plan);
    }

    private void stubDiscountAdjust(long amount) {
        SaasBillAdjustPO adjust = new SaasBillAdjustPO();
        adjust.adjustNo = "AJ1";
        adjust.tenantId = "T1";
        adjust.amount = amount;
        adjust.status = "CONFIRMED";
        when(adjustMapper.selectOne(any())).thenReturn(adjust);
    }

    @Test
    void dispute_creates_adjustment_without_touching_original_bill() {
        SaasBillPO bill = new SaasBillPO();
        bill.billNo = "BL1";
        bill.tenantId = "T1";
        bill.amount = 1000L;
        bill.payable = 1000L;
        bill.status = "UNPAID";
        when(billMapper.selectOne(any())).thenReturn(bill);

        com.pay.milipay.govern.repository.model.SaasBillAdjustPO adjust =
                service().createDisputeAdjust("T1", "BL1", -200L, "计量争议", "U1");

        assertThat(adjust.amount).isEqualTo(-200L);
        assertThat(bill.status).isEqualTo("UNPAID");
        org.mockito.Mockito.verify(billMapper, org.mockito.Mockito.never())
                .updateById(any(SaasBillPO.class));
        org.mockito.Mockito.verify(adjustMapper).insert(adjust);
    }

    @Test
    void only_one_active_subscription_allowed() {
        when(subscriptionMapper.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> service().subscribe("T1", "P1", null, null))
                .isInstanceOf(BizException.class);
    }

    @Test
    void bill_payable_is_amount_minus_discount() {
        stubActivePlan(1000);
        stubDiscountAdjust(-100);
        when(billMapper.selectOne(any())).thenReturn(null);
        SaasBillPO bill = service().generateBill("T1", "202612", "P1", 100, "AJ1",
                LocalDateTime.now().plusDays(7));
        assertThat(bill.amount).isEqualTo(1000);
        assertThat(bill.payable).isEqualTo(900);
        assertThat(bill.status).isEqualTo("UNPAID");
    }

    @Test
    void duplicate_period_returns_existing_bill() {
        stubActivePlan(1000);
        SaasBillPO existing = new SaasBillPO();
        existing.billNo = "BL1";
        when(billMapper.selectOne(any())).thenReturn(existing);
        assertThat(service().generateBill("T1", "202612", "P1", 0, null, LocalDateTime.now()).billNo)
                .isEqualTo("BL1");
    }

    @Test
    void dispute_voids_unpaid_bill_without_touching_amount() {
        SaasBillPO bill = new SaasBillPO();
        bill.billNo = "BL1";
        bill.status = "UNPAID";
        bill.amount = 1000L;
        when(billMapper.selectOne(any())).thenReturn(bill);
        SaasBillPO after = service().voidBill("T1", "BL1", "dispute");
        assertThat(after.status).isEqualTo("VOID");
        assertThat(after.amount).isEqualTo(1000L);
    }

    @Test
    void negative_payable_rejected() {
        stubActivePlan(100);
        stubDiscountAdjust(-200);
        assertThatThrownBy(() -> service().generateBill("T1", "202612", "P1", 200, "AJ1",
                LocalDateTime.now())).isInstanceOf(BizException.class);
    }

    // ------------------------------------------------------------------
    // F11（37 号报告 §5 F11）：试用（TRIAL）租户 / 试用套餐不出账。
    // ------------------------------------------------------------------

    private com.pay.milipay.govern.repository.model.TenantLifecyclePO lifecycle(String status) {
        com.pay.milipay.govern.repository.model.TenantLifecyclePO po =
                new com.pay.milipay.govern.repository.model.TenantLifecyclePO();
        po.tenantId = "T1";
        po.status = status;
        return po;
    }

    private SaasService serviceWithLifecycle(String status) {
        SaasService s = service();
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.govern.service.TenantLifecycleService>
                provider = org.mockito.Mockito.mock(org.springframework.beans.factory.ObjectProvider.class);
        com.pay.milipay.govern.service.TenantLifecycleService lifecycle =
                org.mockito.Mockito.mock(com.pay.milipay.govern.service.TenantLifecycleService.class);
        when(lifecycle.require("T1")).thenReturn(lifecycle(status));
        when(provider.getIfAvailable()).thenReturn(lifecycle);
        org.springframework.test.util.ReflectionTestUtils.setField(s,
                "tenantLifecycleProvider", provider);
        return s;
    }

    @Test
    void trial_tenant_billing_is_rejected() {
        stubActivePlan(1000);
        assertThatThrownBy(() -> serviceWithLifecycle("TRIAL").generateBill(
                "T1", "202612", "P1", 0, null, LocalDateTime.now()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("试用期");
        org.mockito.Mockito.verify(billMapper, org.mockito.Mockito.never()).insert(any());
    }

    @Test
    void active_tenant_billing_still_passes() {
        stubActivePlan(1000);
        SaasBillPO bill = serviceWithLifecycle("ACTIVE").generateBill(
                "T1", "202612", "P1", 0, null, LocalDateTime.now());
        assertThat(bill.status).isEqualTo("UNPAID");
    }

    @Test
    void trial_tier_plan_billing_is_rejected() {
        stubActivePlan(1000);
        SaasPlanPO plan = new SaasPlanPO();
        plan.planNo = "P1";
        plan.tier = "TRIAL";
        plan.price = 1000L;
        plan.status = "ACTIVE";
        when(planMapper.selectOne(any())).thenReturn(plan);
        assertThatThrownBy(() -> service().generateBill("T1", "202612", "P1", 0, null,
                LocalDateTime.now()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("试用套餐");
    }
}
