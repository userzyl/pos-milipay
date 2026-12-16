package com.pay.milipay.route.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.route.repository.DegradeSwitchRepository;
import com.pay.milipay.route.repository.RouteRuleRepository;
import com.pay.milipay.route.repository.RouteWeightRepository;
import com.pay.milipay.route.service.impl.RouteAdminServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** S02：权重只允许 1–100；0/101/空号源均拒绝。 */
class RouteWeightValidationTest {

    private RouteAdminService service;

    @BeforeEach
    void setUp() {
        service = new RouteAdminServiceImpl(mock(RouteRuleRepository.class),
                mock(RouteWeightRepository.class), mock(DegradeSwitchRepository.class));
    }

    private RouteAdminService.WeightCommand command(String sourceNo, Integer weight) {
        return new RouteAdminService.WeightCommand(null, sourceNo, weight, null, null, null);
    }

    @Test
    void zeroWeightIsRejected() {
        assertThatThrownBy(() -> service.saveWeight(command("S1", 0)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("1–100");
    }

    @Test
    void weightAboveHundredIsRejected() {
        assertThatThrownBy(() -> service.saveWeight(command("S1", 101)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("1–100");
    }

    @Test
    void blankSourceIsRejected() {
        assertThatThrownBy(() -> service.saveWeight(command(" ", 50)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("号源必填");
    }
}
