package com.pay.milipay.recon.service;

import com.pay.milipay.recon.*;
import com.pay.milipay.recon.service.*;
import com.pay.milipay.recon.repository.*;
import com.pay.milipay.recon.repository.model.*;

import com.pay.milipay.recon.service.impl.PriceTaxServiceImpl;

import com.pay.milipay.recon.service.impl.AdjustServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.recon.repository.model.AdjustOrderPO;
import com.pay.milipay.recon.repository.model.PriceTaxCheckPO;
import com.pay.milipay.recon.repository.AdjustOrderRepository;
import com.pay.milipay.recon.repository.PriceTaxCheckRepository;
import com.pay.milipay.recon.service.AdjustService;
import com.pay.milipay.recon.service.PriceTaxService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReconComplianceTest {

    @Mock private PriceTaxCheckRepository priceTaxMapper;
    @Mock private AdjustOrderRepository adjustMapper;

    @Test
    void price_tax_mismatch_fails_and_blocks_settlement() {
        PriceTaxService service = new PriceTaxServiceImpl(priceTaxMapper);

        PriceTaxCheckPO check = service.check("T1", "202612", "SETTLE", "SO1", 100, 90);

        assertThat(check.result).isEqualTo("FAIL");
        assertThat(check.delta).isEqualTo(-10);
        verify(priceTaxMapper).insert(any(PriceTaxCheckPO.class));
        when(priceTaxMapper.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> service.assertNoOpenFailure("T1", "202612"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void price_tax_match_passes() {
        PriceTaxCheckPO check = new PriceTaxServiceImpl(priceTaxMapper)
                .check("T1", "202612", "SETTLE", "SO1", 100, 100);
        assertThat(check.result).isEqualTo("PASS");
    }

    @Test
    void adjust_requires_dual_review_before_execute() {
        AdjustService service = new AdjustServiceImpl(adjustMapper);
        AdjustOrderPO po = service.create("T1", "ADJUST", "REF1", "IN", 100, "RECON", "U1");
        assertThat(po.status).isEqualTo("PENDING");

        when(adjustMapper.selectOne(any())).thenReturn(po);
        assertThatThrownBy(() -> service.review("AD1", "U1", "U1", "U1"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void adjust_execute_requires_reviewed_status() {
        AdjustService service = new AdjustServiceImpl(adjustMapper);
        AdjustOrderPO po = new AdjustOrderPO();
        po.adjustNo = "AD1";
        po.status = "PENDING";
        when(adjustMapper.selectOne(any())).thenReturn(po);

        assertThatThrownBy(() -> service.execute("AD1", "VC1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未复核");
    }
}
