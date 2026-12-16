package com.pay.milipay.recon.service;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.recon.repository.AdjustOrderRepository;
import com.pay.milipay.recon.repository.model.AdjustOrderPO;
import com.pay.milipay.recon.service.impl.AdjustOrderApiImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class AdjustOrderApiImplTest {

    private final AdjustOrderRepository mapper = Mockito.mock(AdjustOrderRepository.class);
    private final AdjustOrderApiImpl api = new AdjustOrderApiImpl(mapper);

    @Test
    void require_reviewed_rejects_pending_adjust() {
        AdjustOrderPO po = adjust("PENDING", null, null);
        Mockito.when(mapper.selectOne(Mockito.any())).thenReturn(po);

        assertThatThrownBy(() -> api.requireReviewed("AD1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("双人复核");
    }

    @Test
    void require_reviewed_rejects_same_reviewer() {
        AdjustOrderPO po = adjust("REVIEWED", "U2", "U2");
        Mockito.when(mapper.selectOne(Mockito.any())).thenReturn(po);

        assertThatThrownBy(() -> api.requireReviewed("AD1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("同人");
    }

    @Test
    void mark_executed_writes_voucher_and_status() {
        AdjustOrderPO po = adjust("REVIEWED", "U2", "U3");
        Mockito.when(mapper.selectOne(Mockito.any())).thenReturn(po);

        var snapshot = api.markExecuted("AD1", "VC1");

        assertThat(snapshot.status()).isEqualTo("EXECUTED");
        assertThat(snapshot.voucherNo()).isEqualTo("VC1");
        Mockito.verify(mapper).updateById(po);
    }

    private AdjustOrderPO adjust(String status, String reviewer1, String reviewer2) {
        AdjustOrderPO po = new AdjustOrderPO();
        po.adjustNo = "AD1";
        po.tenantId = "T1";
        po.amount = 100L;
        po.reasonCode = "R1";
        po.status = status;
        po.reviewer1 = reviewer1;
        po.reviewer2 = reviewer2;
        return po;
    }
}
