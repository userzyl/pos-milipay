package com.pay.milipay.merchant.domain.policy;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** S03：结算账户变更冷静期。 */
class SettlementChangePolicyTest {

    @Test
    void withinCooldownIsRejected() {
        LocalDateTime now = LocalDateTime.now();
        assertThatThrownBy(() -> SettlementChangePolicy.assertCoolingOff(
                now.minusHours(1), now, 24))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("冷却中");
    }

    @Test
    void afterCooldownIsAllowed() {
        LocalDateTime now = LocalDateTime.now();
        assertThatCode(() -> SettlementChangePolicy.assertCoolingOff(
                now.minusHours(25), now, 24)).doesNotThrowAnyException();
        assertThatCode(() -> SettlementChangePolicy.assertCoolingOff(
                null, now, 24)).doesNotThrowAnyException();
    }
}
