package com.pay.milipay.risk.service;

import com.pay.milipay.risk.service.impl.RiskLevelServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.risk.domain.enums.RiskGrade;
import com.pay.milipay.risk.repository.model.RiskLevelPO;
import com.pay.milipay.risk.repository.RiskLevelRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RiskLevelServiceTest {

    @Mock
    private RiskLevelRepository levelMapper;

    private RiskLevelService service() {
        return new RiskLevelServiceImpl(levelMapper);
    }

    private RiskLevelPO record(String level) {
        RiskLevelPO po = new RiskLevelPO();
        po.tenantId = "T0001";
        po.mchNo = "M0001";
        po.level = level;
        po.changedAt = LocalDateTime.now().minusDays(1);
        return po;
    }

    @Test
    void without_history_defaults_to_low() {
        when(levelMapper.selectOne(any())).thenReturn(null);

        RiskLevelService.LevelState state = service().current("T0001", "M0001");

        assertThat(state.grade()).isEqualTo(RiskGrade.LOW);
        assertThat(state.policy().settlementDays()).isEqualTo(1);
    }

    @Test
    void auto_escalation_is_allowed_and_recorded() {
        when(levelMapper.selectOne(any())).thenReturn(record("LOW"));

        RiskLevelService.LevelState state = service().change(new RiskLevelService.ChangeCommand(
                "T0001", "M0001", "HIGH", 80, "投诉拒付集中", "U0001", false));

        assertThat(state.grade()).isEqualTo(RiskGrade.HIGH);
        ArgumentCaptor<RiskLevelPO> captor = ArgumentCaptor.forClass(RiskLevelPO.class);
        verify(levelMapper).insert(captor.capture());
        assertThat(captor.getValue().changedFrom).isEqualTo("LOW");
        assertThat(captor.getValue().basis).isNotBlank();
    }

    @Test
    void downgrade_without_manual_confirmation_is_rejected() {
        when(levelMapper.selectOne(any())).thenReturn(record("HIGH"));

        assertThatThrownBy(() -> service().change(new RiskLevelService.ChangeCommand(
                "T0001", "M0001", "MID", null, "整改完成", "U0001", false)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("人工确认");
    }

    @Test
    void downgrade_more_than_one_step_is_rejected() {
        when(levelMapper.selectOne(any())).thenReturn(record("HIGH"));

        assertThatThrownBy(() -> service().change(new RiskLevelService.ChangeCommand(
                "T0001", "M0001", "LOW", null, "整改完成", "U0001", true)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("一档");
    }

    @Test
    void assessment_never_downgrades_automatically() {
        when(levelMapper.selectOne(any())).thenReturn(record("HIGH"));

        RiskLevelService.LevelState state = service().assess(new RiskLevelService.AssessCommand(
                "T0001", "M0001", "SYSTEM", null, false, false, false, true, 10));

        assertThat(state.grade()).isEqualTo(RiskGrade.HIGH);
    }

    @Test
    void assessment_escalates_when_factors_worsen() {
        when(levelMapper.selectOne(any())).thenReturn(record("LOW"));

        RiskLevelService.LevelState state = service().assess(new RiskLevelService.AssessCommand(
                "T0001", "M0001", "SYSTEM", null, true, true, false, true, 60));

        assertThat(state.grade()).isEqualTo(RiskGrade.HIGH);
    }

    @Test
    void unknown_stored_level_is_treated_as_strictest() {
        when(levelMapper.selectOne(any())).thenReturn(record("X9"));

        RiskLevelService.LevelState state = service().current("T0001", "M0001");

        assertThat(state.grade()).isEqualTo(RiskGrade.HIGH);
    }
}
