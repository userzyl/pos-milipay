package com.pay.milipay.merchant.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** §1.2 / §5.7.3、§5.7.5：费率恒等式与自助调价边界。 */
class RateIdentityValidatorTest {

    @Test
    void identityHolds() {
        // 0.38% = 0.20% 成本 + 0.15% 分润 + 0.03% 留存
        assertThat(RateIdentityValidator.check(new RateIdentityValidator.Check(
                38, 20, 15, 3, null))).isNull();
    }

    @Test
    void identityBrokenWhenSpProfitChangesWithoutPlatformAdjust() {
        // 验收要点 2：分润 0.15% → 0.16%，平台留存不变（3），合计 39 ≠ 38
        RateIdentityValidator.Violation violation = RateIdentityValidator.check(
                new RateIdentityValidator.Check(38, 20, 16, 3, null));

        assertThat(violation).isNotNull();
        assertThat(violation.code()).isEqualTo("IDENTITY_BROKEN");
        assertThat(violation.message()).contains("恒等式不成立");
    }

    @Test
    void belowCostIsRejected() {
        // 验收要点 1：商户费率低于通道成本
        RateIdentityValidator.Violation violation = RateIdentityValidator.check(
                new RateIdentityValidator.Check(10, 20, 0, 0, null));

        assertThat(violation.code()).isEqualTo("BELOW_COST");
        assertThat(violation.message()).contains("0.20%");
    }

    @Test
    void aboveContractCapIsRejected() {
        RateIdentityValidator.Violation violation = RateIdentityValidator.check(
                new RateIdentityValidator.Check(60, 20, 10, 30, 50));

        assertThat(violation.code()).isEqualTo("ABOVE_CONTRACT");
        assertThat(violation.message()).contains("0.50%");
    }

    @Test
    void negativeComponentsAreRejected() {
        assertThat(RateIdentityValidator.check(new RateIdentityValidator.Check(
                38, -1, 15, 3, null)).code()).isEqualTo("NEGATIVE_RATE");
    }

    @Test
    void zeroCostIsAllowedForFreeChannel() {
        assertThat(RateIdentityValidator.check(new RateIdentityValidator.Check(
                10, 0, 7, 3, null))).isNull();
    }

    @Test
    void selfServiceRejectsBelowFloorAndAboveCapWithoutTruncation() {
        assertThat(RateIdentityValidator.checkSelfService(19, 20, 60, 1).code())
                .isEqualTo("BELOW_FLOOR");
        assertThat(RateIdentityValidator.checkSelfService(61, 20, 60, 1).code())
                .isEqualTo("ABOVE_CAP");
    }

    @Test
    void selfServiceEnforcesStep() {
        assertThat(RateIdentityValidator.checkSelfService(25, 20, 60, 5)).isNull();
        assertThat(RateIdentityValidator.checkSelfService(23, 20, 60, 5).code())
                .isEqualTo("STEP_INVALID");
    }

    @Test
    void bpToPercentFormatsTwoDecimals() {
        assertThat(RateIdentityValidator.bpToPercent(38)).isEqualTo("0.38%");
        assertThat(RateIdentityValidator.bpToPercent(10000)).isEqualTo("100.00%");
    }
}
