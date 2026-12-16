package com.pay.milipay.risk.service;

import com.pay.milipay.risk.service.impl.AmlReportServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.risk.repository.model.AmlReportPO;
import com.pay.milipay.risk.repository.AmlReportRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AmlReportServiceTest {

    @Mock
    private AmlReportRepository reportMapper;

    private AmlReportService service() {
        return new AmlReportServiceImpl(reportMapper);
    }

    private AmlReportService.SubmitCommand command() {
        return new AmlReportService.SubmitCommand("AR001", "T0001", "M0001", "SUSPICIOUS",
                500_000L, "[\"P001\"]", "监管机构", LocalDateTime.now());
    }

    @Test
    void duplicate_report_no_is_idempotent_and_not_inserted_twice() {
        AmlReportPO existing = new AmlReportPO();
        existing.reportNo = "AR001";
        when(reportMapper.selectOne(any())).thenReturn(existing);

        AmlReportService.SubmitResult result = service().submit(command());

        assertThat(result.created()).isFalse();
        assertThat(result.report().reportNo).isEqualTo("AR001");
        verify(reportMapper, never()).insert(any(AmlReportPO.class));
    }

    @Test
    void first_submission_inserts_and_returns_created() {
        when(reportMapper.selectOne(any())).thenReturn(null);

        AmlReportService.SubmitResult result = service().submit(command());

        assertThat(result.created()).isTrue();
        assertThat(result.report().status).isEqualTo("SUBMITTED");
        verify(reportMapper).insert(any(AmlReportPO.class));
    }

    @Test
    void invalid_report_type_is_rejected() {
        assertThatThrownBy(() -> service().submit(new AmlReportService.SubmitCommand(
                null, "T0001", "M0001", "OTHER", 1L, null, null, null)))
                .isInstanceOf(BizException.class);
    }
}
