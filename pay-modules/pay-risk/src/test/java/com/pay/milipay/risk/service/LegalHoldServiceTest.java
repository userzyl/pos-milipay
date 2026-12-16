package com.pay.milipay.risk.service;

import com.pay.milipay.risk.service.impl.LegalHoldServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.risk.repository.model.LegalHoldPO;
import com.pay.milipay.risk.repository.LegalHoldRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LegalHoldServiceTest {

    @Mock
    private LegalHoldRepository holdMapper;

    private LegalHoldService service() {
        return new LegalHoldServiceImpl(holdMapper);
    }

    @Test
    void registration_requires_authority_and_document_reference() {
        assertThatThrownBy(() -> service().register(new LegalHoldService.RegisterCommand(
                "T0001", "MCH", "M0001", "诉讼保全", null, "（2026）执1号", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("来函单位");
    }

    @Test
    void registration_blocks_archive_destroy_and_cleanup_by_default() {
        LegalHoldPO saved = service().register(new LegalHoldService.RegisterCommand(
                "T0001", "MCH", "M0001", "诉讼保全", "某法院", "（2026）执1号", null));

        ArgumentCaptor<LegalHoldPO> captor = ArgumentCaptor.forClass(LegalHoldPO.class);
        verify(holdMapper).insert(captor.capture());
        assertThat(captor.getValue().status).isEqualTo("ACTIVE");
        assertThat(captor.getValue().blockTargets)
                .contains("ARCHIVE", "DESTROY", "CLEANUP");
        assertThat(saved.scopeType).isEqualTo("MCH");
    }

    @Test
    void release_requires_approver() {
        assertThatThrownBy(() -> service().release("LH001", " "))
                .isInstanceOf(BizException.class);
    }

    @Test
    void release_marks_hold_released_with_approver() {
        LegalHoldPO existing = new LegalHoldPO();
        existing.holdNo = "LH001";
        existing.status = "ACTIVE";
        when(holdMapper.selectOne(any())).thenReturn(existing);

        LegalHoldPO released = service().release("LH001", "U0009");

        assertThat(released.status).isEqualTo("RELEASED");
        assertThat(released.approver).isEqualTo("U0009");
        verify(holdMapper).updateById(existing);
    }
}
