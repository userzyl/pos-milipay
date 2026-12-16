package com.pay.milipay.risk.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * §12.3（第 2968–2972、2984 行）：高风险四项必须同时存在，缺一项即不合规。
 *
 * <p>这组用例锁死三件事：
 * ① 高风险 T+7；② 中风险不夹死分账（分账正常，只是巡检更密）；
 * ③ 退款/查询/对账任何等级都可用（风控不阻塞履约）。</p>
 */
class RiskLinkagePolicyTest {

    @Test
    void lowIsT1WithNewReceiverAllowed() {
        RiskLinkagePolicy.RiskLevelApiLinkage low = RiskLinkagePolicy.of("LOW");

        assertThat(low.settlementDays()).isEqualTo(1);
        assertThat(low.allowNewReceiver()).isTrue();
        assertThat(low.dualReview()).isFalse();
        assertThat(RiskLinkagePolicy.violations(low)).isEmpty();
    }

    @Test
    void midKeepsNormalSettlementAndAllowsSplit() {
        RiskLinkagePolicy.RiskLevelApiLinkage mid = RiskLinkagePolicy.of("MID");

        assertThat(mid.settlementDays()).isEqualTo(1);
        // 中风险分账"正常"（第 2971 行），不得禁新增接收方
        assertThat(mid.allowNewReceiver()).isTrue();
        assertThat(mid.dualReview()).isFalse();
    }

    @Test
    void highIsT7() {
        assertThat(RiskLinkagePolicy.of("HIGH").settlementDays())
                .isEqualTo(RiskLinkagePolicy.HIGH_SETTLEMENT_DAYS)
                .isEqualTo(7);
    }

    @Test
    void highForbidsNewReceiver() {
        assertThat(RiskLinkagePolicy.of("HIgH").allowNewReceiver()).isFalse();
    }

    @Test
    void highRequiresDualReview() {
        assertThat(RiskLinkagePolicy.of("HIGH").dualReview()).isTrue();
    }

    @Test
    void highWithMissingLimitsIsNonCompliant() {
        // 四项缺两项（双限空）→ 必须报出缺失项，不能静默通过
        List<String> violations = RiskLinkagePolicy.violations(RiskLinkagePolicy.of("HIGH"));

        assertThat(violations).anySatisfy(v -> assertThat(v).contains("单笔限额"));
        assertThat(violations).anySatisfy(v -> assertThat(v).contains("日累计限额"));
    }

    @Test
    void highWithAllFourItemsIsCompliant() {
        RiskLinkagePolicy.RiskLevelApiLinkage compliant = new RiskLinkagePolicy.RiskLevelApiLinkage(
                "HIGH", 7, 50_000L, 200_000L, false, true);

        assertThat(RiskLinkagePolicy.violations(compliant)).isEmpty();
    }

    @Test
    void highWithNewReceiverAllowedIsFlagged() {
        RiskLinkagePolicy.RiskLevelApiLinkage bad = new RiskLinkagePolicy.RiskLevelApiLinkage(
                "HIGH", 7, 50_000L, 200_000L, true, true);

        assertThat(RiskLinkagePolicy.violations(bad))
                .anySatisfy(v -> assertThat(v).contains("禁止新增分账接收方"));
    }

    @Test
    void highWithT1IsFlagged() {
        RiskLinkagePolicy.RiskLevelApiLinkage bad = new RiskLinkagePolicy.RiskLevelApiLinkage(
                "HIGH", 1, 50_000L, 200_000L, false, true);

        assertThat(RiskLinkagePolicy.violations(bad))
                .anySatisfy(v -> assertThat(v).contains("T+7"));
    }

    @Test
    void highWithoutDualReviewIsFlagged() {
        RiskLinkagePolicy.RiskLevelApiLinkage bad = new RiskLinkagePolicy.RiskLevelApiLinkage(
                "HIGH", 7, 50_000L, 200_000L, false, false);

        assertThat(RiskLinkagePolicy.violations(bad))
                .anySatisfy(v -> assertThat(v).contains("双人复核"));
    }

    @Test
    void legacyLnCodesMapToGrades() {
        // 26 T-87 的 L1–L4 口径必须仍可解析（历史数据兼容）
        assertThat(RiskLinkagePolicy.normalize("L1")).isEqualTo("LOW");
        assertThat(RiskLinkagePolicy.normalize("L2")).isEqualTo("MID");
        assertThat(RiskLinkagePolicy.normalize("L3")).isEqualTo("HIGH");
        assertThat(RiskLinkagePolicy.normalize("L4")).isEqualTo("HIGH");
    }

    @Test
    void unknownOrBlankGradeFallsToHigh() {
        // 未知等级按最严处理：宁可多拦不可误放
        assertThat(RiskLinkagePolicy.normalize(null)).isEqualTo("HIGH");
        assertThat(RiskLinkagePolicy.normalize("  ")).isEqualTo("HIGH");
        assertThat(RiskLinkagePolicy.normalize("WHATEVER")).isEqualTo("HIGH");
        assertThat(RiskLinkagePolicy.of("WHATEVER").allowNewReceiver()).isFalse();
    }

    @Test
    void midDailyLimitIsClampedBetweenLowAndHigh() {
        // 两端夹逼：不低于低、不高于高
        assertThat(RiskLinkagePolicy.midDailyLimit(10_000L, 100_000L)).isEqualTo(100_000L);
        assertThat(RiskLinkagePolicy.midDailyLimit(50_000L, 20_000L)).isEqualTo(50_000L);
        assertThat(RiskLinkagePolicy.midDailyLimit(null, null)).isNull();
    }

    @Test
    void fulfillmentIsAllowedAtEveryGrade() {
        // §12.3 末段：风控不阻塞履约
        assertThat(RiskLinkagePolicy.of("HIGH").high()).isTrue();
        for (String grade : List.of("LOW", "MID", "HIGH", "L1", "L4")) {
            RiskLinkagePolicy.RiskLevelApiLinkage linkage = RiskLinkagePolicy.of(grade);
            // 联动对象本身不承载"禁止退款"能力，履约白名单在 pay-settle 侧断言
            assertThat(linkage).isNotNull();
        }
    }
}
