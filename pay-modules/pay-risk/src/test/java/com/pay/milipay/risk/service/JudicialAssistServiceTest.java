package com.pay.milipay.risk.service;

import com.pay.milipay.risk.service.impl.JudicialAssistServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.risk.repository.model.JudicialAssistPO;
import com.pay.milipay.risk.repository.JudicialAssistRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JudicialAssistServiceTest {

    @Mock
    private JudicialAssistRepository assistMapper;

    private JudicialAssistService service() {
        return new JudicialAssistServiceImpl(assistMapper);
    }

    @Test
    void registration_without_document_reference_is_rejected() {
        assertThatThrownBy(() -> service().register(
                new JudicialAssistService.RegisterCommand(null, "某法院", " ", "交易流水")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("文书编号");
    }

    @Test
    void registration_generates_assist_number() {
        JudicialAssistPO po = service().register(
                new JudicialAssistService.RegisterCommand(null, "某法院", "（2026）执1号", "交易流水"));

        assertThat(po.assistNo).startsWith("JA");
        verify(assistMapper).insert(any(JudicialAssistPO.class));
    }

    @Test
    void execution_requires_two_distinct_executors() {
        assertThatThrownBy(() -> service().execute("JA001",
                new JudicialAssistService.ExecuteCommand("U0001", "U0001", "已交付", "ref")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("同一人");
    }

    @Test
    void execution_records_both_executors_once() {
        JudicialAssistPO existing = new JudicialAssistPO();
        existing.assistNo = "JA001";
        when(assistMapper.selectOne(any())).thenReturn(existing);

        JudicialAssistPO executed = service().execute("JA001",
                new JudicialAssistService.ExecuteCommand("U0001", "U0002", "已交付", "ref"));

        assertThat(executed.executedAt).isNotNull();
        assertThat(executed.executor1).isEqualTo("U0001");
        assertThat(executed.executor2).isEqualTo("U0002");
        verify(assistMapper).updateById(existing);
    }

    @Test
    void repeated_execution_is_idempotent() {
        JudicialAssistPO existing = new JudicialAssistPO();
        existing.assistNo = "JA001";
        existing.executedAt = LocalDateTime.now().minusDays(1);
        existing.executor1 = "U0001";
        existing.executor2 = "U0002";
        when(assistMapper.selectOne(any())).thenReturn(existing);

        JudicialAssistPO executed = service().execute("JA001",
                new JudicialAssistService.ExecuteCommand("U0003", "U0004", "再次执行", "ref2"));

        assertThat(executed.executor1).isEqualTo("U0001");
    }
}
