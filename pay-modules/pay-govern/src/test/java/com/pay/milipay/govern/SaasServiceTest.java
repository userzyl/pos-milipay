package com.pay.milipay.govern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.entity.SaasBillPO;
import com.pay.milipay.govern.service.SaasService;
import com.pay.milipay.govern.tenantmapper.SaasBillMapper;
import com.pay.milipay.govern.tenantmapper.SaasSubscriptionMapper;
import com.pay.milipay.govern.tenantmapper.SaasUsageMapper;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SaasServiceTest {

    @Mock private SaasSubscriptionMapper subscriptionMapper;
    @Mock private SaasUsageMapper usageMapper;
    @Mock private SaasBillMapper billMapper;

    private SaasService service() {
        return new SaasService(subscriptionMapper, usageMapper, billMapper);
    }

    @Test
    void only_one_active_subscription_allowed() {
        when(subscriptionMapper.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> service().subscribe("T1", "P1", null, null))
                .isInstanceOf(BizException.class);
    }

    @Test
    void bill_payable_is_amount_minus_discount() {
        when(billMapper.selectOne(any())).thenReturn(null);
        SaasBillPO bill = service().generateBill("T1", "202612", "P1", 1000, 100,
                LocalDateTime.now().plusDays(7));
        assertThat(bill.payable).isEqualTo(900);
        assertThat(bill.status).isEqualTo("UNPAID");
    }

    @Test
    void duplicate_period_returns_existing_bill() {
        SaasBillPO existing = new SaasBillPO();
        existing.billNo = "BL1";
        when(billMapper.selectOne(any())).thenReturn(existing);
        assertThat(service().generateBill("T1", "202612", "P1", 1000, 0, LocalDateTime.now()).billNo)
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
        assertThatThrownBy(() -> service().generateBill("T1", "202612", "P1", 100, 200,
                LocalDateTime.now())).isInstanceOf(BizException.class);
    }
}
