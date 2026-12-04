package com.pay.milipay.settle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.settle.entity.ProfitBillPO;
import com.pay.milipay.settle.entity.ProfitOrderPO;
import com.pay.milipay.settle.mapper.ProfitBillMapper;
import com.pay.milipay.settle.mapper.ProfitOrderMapper;
import com.pay.milipay.settle.service.ProfitService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProfitServiceTest {

    @Mock private ProfitOrderMapper orderMapper;
    @Mock private ProfitBillMapper billMapper;

    private ProfitService service() {
        return new ProfitService(orderMapper, billMapper);
    }

    @Test
    void profit_amount_rounds_half_up() {
        ProfitOrderPO po = service().calculate("T1", "202612", "SP1", 1, 1000, 333, "R1");
        assertThat(po.amount).isEqualTo(33);
        verify(orderMapper).insert(any(ProfitOrderPO.class));
    }

    @Test
    void unconfirmed_profit_cannot_be_paid() {
        ProfitOrderPO po = new ProfitOrderPO();
        po.profitNo = "PF1";
        po.status = "CALCULATED";
        when(orderMapper.selectOne(any())).thenReturn(po);
        assertThatThrownBy(() -> service().createBill("T1", "PF1", "BALANCE"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void confirmed_profit_creates_pending_bill() {
        ProfitOrderPO po = new ProfitOrderPO();
        po.profitNo = "PF1";
        po.status = "CONFIRMED";
        po.amount = 100L;
        when(orderMapper.selectOne(any())).thenReturn(po);
        ProfitBillPO bill = service().createBill("T1", "PF1", "BALANCE");
        assertThat(bill.status).isEqualTo("PENDING");
        verify(billMapper).insert(any(ProfitBillPO.class));
    }
}
