package com.pay.milipay.govern.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** §15.2 代操作：24 小时、资金禁止、双人复核、脱敏快照。 */
class ActAsPolicyTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 13, 10, 0);

    @Test
    void reasonAndTargetAreMandatory() {
        assertThatThrownBy(() -> ActAsPolicy.assertRequest(" ", "T1", NOW, NOW.plusHours(1)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("原因");
        assertThatThrownBy(() -> ActAsPolicy.assertRequest("排查", " ", NOW, NOW.plusHours(1)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("被代理租户");
    }

    @Test
    void maxTwentyFourHours() {
        assertThatThrownBy(() -> ActAsPolicy.assertRequest("排查", "T1", NOW, NOW.plusHours(25)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("24");
        ActAsPolicy.assertRequest("排查", "T1", NOW, NOW.plusHours(24));
    }

    @Test
    void financeTransferAndAdjustAreForbidden() {
        assertThatThrownBy(() -> ActAsPolicy.assertScopeAllowed("{\"pages\":[\"FINANCE_TRANSFER\"]}"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("禁止代操作");
        assertThatThrownBy(() -> ActAsPolicy.assertScopeAllowed("{\"pages\":[\"FINANCE_ADJUST\"]}"))
                .isInstanceOf(BizException.class);
        ActAsPolicy.assertScopeAllowed("{\"pages\":[\"TRADE_READ\"]}");
    }

    @Test
    void approverMustDifferFromApplicant() {
        assertThatThrownBy(() -> ActAsPolicy.assertApprover("u1", "u1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("申请人本人");
        ActAsPolicy.assertApprover("u1", "u2");
    }

    @Test
    void expiredApprovalCannotEnter() {
        assertThatThrownBy(() -> ActAsPolicy.assertActive(NOW.minusHours(1), NOW.minusMinutes(1), NOW))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("过期");
    }

    @Test
    void snapshotMasksSensitiveValues() {
        String masked = ActAsPolicy.maskSnapshot(
                "{\"mobile\":\"13800001234\",\"secret\":\"abc\",\"page\":\"trade\"}");
        assertThat(masked).doesNotContain("13800001234").doesNotContain("\"abc\"");
        assertThat(masked).contains("trade");
    }
}
