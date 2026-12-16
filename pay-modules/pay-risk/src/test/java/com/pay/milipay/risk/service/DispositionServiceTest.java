package com.pay.milipay.risk.service;

import com.pay.milipay.risk.service.impl.DispositionServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.risk.repository.model.DispositionRecordPO;
import com.pay.milipay.risk.repository.DispositionRecordRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DispositionServiceTest {

    @Mock
    private DispositionRecordRepository dispositionMapper;

    private DispositionService service() {
        return new DispositionServiceImpl(dispositionMapper);
    }

    @Test
    void disposition_requires_operator_reason_and_deadline() {
        assertThatThrownBy(() -> service().create(new DispositionService.CreateCommand(
                "T0001", "M0001", "U0001", "风险处置", null, "MERCHANT", "M0001")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("期限");
    }

    @Test
    void disposition_is_appended_with_generated_number() {
        DispositionRecordPO po = service().create(new DispositionService.CreateCommand(
                "T0001", "M0001", "U0001", "限制新增", LocalDateTime.now().plusDays(30),
                "MERCHANT", "M0001"));

        assertThat(po.dispositionNo).startsWith("DP");
        assertThat(po.scope).isEqualTo("MERCHANT");
        verify(dispositionMapper).insert(any(DispositionRecordPO.class));
    }

    @Test
    void invalid_scope_is_rejected() {
        assertThatThrownBy(() -> service().create(new DispositionService.CreateCommand(
                "T0001", "M0001", "U0001", "理由", LocalDateTime.now().plusDays(1), "UNKNOWN", null)))
                .isInstanceOf(BizException.class);
    }
}
