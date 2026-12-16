package com.pay.milipay.risk.service;

import com.pay.milipay.risk.service.impl.RiskRuleAdminServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.risk.repository.model.RiskRulePO;
import com.pay.milipay.risk.repository.RiskRuleRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RiskRuleAdminServiceTest {

    @Mock
    private RiskRuleRepository ruleMapper;

    private RiskRuleAdminService service() {
        return new RiskRuleAdminServiceImpl(ruleMapper, new ObjectMapper());
    }

    private RiskRuleAdminService.RuleDraft draft(String dimension, String action, String json) {
        return new RiskRuleAdminService.RuleDraft("R1", "AMOUNT_RULE", dimension, json, action, 10,
                LocalDateTime.now());
    }

    @Test
    void unknown_dimension_cannot_be_published() {
        assertThatThrownBy(() -> service().publish(
                draft("UNKNOWN", "BLOCK", "{\"op\":\"GT\",\"value\":1}")))
                .isInstanceOf(BizException.class);
    }

    @Test
    void unknown_action_cannot_be_published() {
        assertThatThrownBy(() -> service().publish(
                draft("AMOUNT", "DROP", "{\"op\":\"GT\",\"value\":1}")))
                .isInstanceOf(BizException.class);
    }

    @Test
    void condition_without_operator_cannot_be_published() {
        assertThatThrownBy(() -> service().publish(draft("AMOUNT", "BLOCK", "{\"value\":1}")))
                .isInstanceOf(BizException.class);
    }

    @Test
    void publish_creates_new_version_and_expires_previous() {
        when(ruleMapper.selectCount(any())).thenReturn(2L);

        RiskRulePO published = service().publish(
                draft("AMOUNT", "BLOCK", "{\"op\":\"GTE\",\"value\":10000}"));

        assertThat(published.ruleVersion).isEqualTo("v3");
        assertThat(published.status).isEqualTo("EFFECTIVE");
        verify(ruleMapper).update(any(), any());
        ArgumentCaptor<RiskRulePO> captor = ArgumentCaptor.forClass(RiskRulePO.class);
        verify(ruleMapper).insert(captor.capture());
        assertThat(captor.getValue().action).isEqualTo("BLOCK");
    }

    @Test
    void rollback_to_unknown_version_is_rejected() {
        when(ruleMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service().rollback("R1", "v9"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void rollback_reactivates_target_version_immediately() {
        RiskRulePO target = new RiskRulePO();
        target.id = 9L;
        target.ruleNo = "R1";
        target.ruleVersion = "v2";
        when(ruleMapper.selectOne(any())).thenReturn(target);
        when(ruleMapper.selectById(9L)).thenReturn(target);

        RiskRulePO result = service().rollback("R1", "v2");

        assertThat(result.ruleVersion).isEqualTo("v2");
    }
}
