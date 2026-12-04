package com.pay.milipay.settle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.settle.entity.InvoicePO;
import com.pay.milipay.settle.mapper.InvoiceMapper;
import com.pay.milipay.settle.service.InvoiceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class InvoiceServiceTest {

    @Mock private InvoiceMapper mapper;

    @Test
    void blue_invoice_tax_is_inclusive() {
        InvoicePO po = new InvoiceService(mapper).issue("T1", "BLUE", null, "SERVICE_FEE",
                1060, 600, "Buyer");
        assertThat(po.taxAmount).isEqualTo(60); // 1060 * 600 / 10600
        verify(mapper).insert(any(InvoicePO.class));
    }

    @Test
    void red_invoice_requires_origin_and_equal_amount() {
        InvoiceService service = new InvoiceService(mapper);
        assertThatThrownBy(() -> service.issue("T1", "RED", null, null, 100, 600, "B"))
                .isInstanceOf(BizException.class);
        InvoicePO origin = new InvoicePO();
        origin.invoiceNo = "IV1";
        origin.tenantId = "T1";
        origin.amount = 100L;
        origin.status = "ISSUED";
        when(mapper.selectOne(any())).thenReturn(origin);
        assertThatThrownBy(() -> service.issue("T1", "RED", "IV1", null, 90, 600, "B"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("金额");
    }

    @Test
    void red_invoice_marks_origin_flushed() {
        InvoicePO origin = new InvoicePO();
        origin.invoiceNo = "IV1";
        origin.tenantId = "T1";
        origin.amount = 100L;
        origin.status = "ISSUED";
        when(mapper.selectOne(any())).thenReturn(origin);

        new InvoiceService(mapper).issue("T1", "RED", "IV1", null, 100, 600, "B");

        assertThat(origin.status).isEqualTo("RED_FLUSHED");
        verify(mapper).insert(any(InvoicePO.class));
    }
}
