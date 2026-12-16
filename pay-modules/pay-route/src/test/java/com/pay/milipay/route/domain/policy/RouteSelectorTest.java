package com.pay.milipay.route.domain.policy;

import com.pay.milipay.route.*;
import com.pay.milipay.route.service.*;
import com.pay.milipay.route.repository.*;
import com.pay.milipay.route.repository.model.*;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.contracts.channel.ChannelQueryApi.SourceSnapshot;
import com.pay.milipay.route.domain.policy.RouteSelector;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RouteSelectorTest {

    private SourceSnapshot source(String no, String status, long quota, Set<String> scenes,
                                  int health, long cost) {
        return new SourceSnapshot(no, "WXPAY", "SP0001", status, quota, cost, scenes,
                Set.of("SUPPORT_REFUND", "NATIVE", "QR"), health);
    }

    private final Set<String> nativeScene = Set.of("NATIVE");

    @Test
    void five_steps_eliminate_in_order_and_select_weighted_candidate() {
        List<SourceSnapshot> sources = List.of(
                source("S1", "EFFECTIVE", 1000, nativeScene, 90, 10),
                source("S2", "WARNING", 1000, nativeScene, 90, 5),
                source("S3", "EFFECTIVE", 50, nativeScene, 90, 1),
                source("S4", "EFFECTIVE", 1000, Set.of("QR"), 90, 1),
                source("S5", "EFFECTIVE", 1000, nativeScene, 50, 1));
        RouteSelector.Selection result = RouteSelector.select(100, "NATIVE", "req-1", sources,
                Map.of("S1", 100, "S2", 100), Set.of(), Set.of(), false);

        assertThat(result.ok()).isTrue();
        assertThat(result.selectedSource()).isIn("S1", "S2");
        assertThat(result.candidates()).hasSize(2);
        assertThat(result.eliminated()).extracting(e -> e.sourceNo() + ":" + e.step())
                .contains("S3:LIMIT", "S4:SCENE", "S5:WEIGHT");
        // M01：健康分不再参与淘汰，S5 仅因未配权重被淘汰
        assertThat(result.eliminated()).extracting(e -> e.sourceNo() + ":" + e.reason())
                .contains("S5:WEIGHT_ZERO");
    }

    @Test
    void capability_gate_eliminates_unsupported_scene_before_status() {
        SourceSnapshot noCapability = new SourceSnapshot("S1", "WXPAY", "SP0001", "EFFECTIVE",
                1000, 1, nativeScene, Set.of("QR"), 90);
        SourceSnapshot supported = source("S2", "EFFECTIVE", 1000, nativeScene, 90, 1);
        RouteSelector.Selection result = RouteSelector.select(10, "NATIVE", "k",
                List.of(noCapability, supported), Map.of("S1", 50, "S2", 50),
                Set.of(), Set.of(), false);

        assertThat(result.eliminated()).extracting(e -> e.sourceNo() + ":" + e.step())
                .contains("S1:CAPABILITY");
        assertThat(result.selectedSource()).isEqualTo("S2");
    }

    @Test
    void health_low_still_participates_in_weighted_selection() {
        List<SourceSnapshot> sources = List.of(
                source("S1", "EFFECTIVE", 1000, nativeScene, 30, 1),
                source("S2", "EFFECTIVE", 1000, nativeScene, 90, 1));
        RouteSelector.Selection result = RouteSelector.select(10, "NATIVE", "k", sources,
                Map.of("S1", 50, "S2", 50), Set.of(), Set.of(), false);

        // M01：健康分只展示，不参与淘汰也不降权；低健康号源仍是候选
        assertThat(result.eliminated()).extracting(e -> e.sourceNo() + ":" + e.step())
                .doesNotContain("S1:STATUS", "S1:WEIGHT");
        assertThat(result.candidates()).hasSize(2);
        assertThat(result.selectedSource()).isIn("S1", "S2");
    }

    @Test
    void no_route_reason_distinguishes_quota_scene_weight_and_degrade() {
        List<SourceSnapshot> quota = List.of(source("S1", "EFFECTIVE", 10, nativeScene, 90, 1));
        assertThat(RouteSelector.select(100, "NATIVE", "k", quota,
                Map.of("S1", 50), Set.of(), Set.of(), false).noRouteReason())
                .isEqualTo("ALL_QUOTA_EXHAUSTED");

        List<SourceSnapshot> scene = List.of(source("S1", "EFFECTIVE", 1000, Set.of("QR"), 90, 1));
        assertThat(RouteSelector.select(100, "NATIVE", "k", scene,
                Map.of("S1", 50), Set.of(), Set.of(), false).noRouteReason())
                .isEqualTo("ALL_SCENE_NOT_OPEN");

        List<SourceSnapshot> weight = List.of(source("S1", "EFFECTIVE", 1000, nativeScene, 90, 1));
        assertThat(RouteSelector.select(100, "NATIVE", "k", weight,
                Map.of("S1", 0), Set.of(), Set.of(), false).noRouteReason())
                .isEqualTo("ALL_WEIGHT_ZERO");

        assertThat(RouteSelector.select(100, "NATIVE", "k", weight,
                Map.of("S1", 50), Set.of(), Set.of("WXPAY"), false).noRouteReason())
                .isEqualTo("ALL_CHANNEL_UNAVAILABLE");
    }

    @Test
    void mixed_causes_return_primary_reason_instead_of_no_route() {
        // V-16：停用 + 额度不足并存时返回主因（status 优先），淘汰明细仍全量保留。
        List<SourceSnapshot> mixed = List.of(
                source("S1", "DISABLED", 1000, nativeScene, 90, 1),
                source("S2", "EFFECTIVE", 10, nativeScene, 90, 1));
        RouteSelector.Selection result = RouteSelector.select(100, "NATIVE", "k", mixed,
                Map.of("S1", 50, "S2", 50), Set.of(), Set.of(), false);
        assertThat(result.ok()).isFalse();
        assertThat(result.noRouteReason()).isEqualTo("ALL_CHANNEL_UNAVAILABLE");
        assertThat(result.eliminated()).extracting(e -> e.sourceNo() + ":" + e.step())
                .contains("S1:STATUS", "S2:LIMIT");
    }

    @Test
    void weighted_selection_is_reproducible_with_fixed_seed() {
        List<SourceSnapshot> sources = List.of(
                source("S1", "EFFECTIVE", 1000, nativeScene, 90, 1),
                source("S2", "EFFECTIVE", 1000, nativeScene, 90, 1));
        Map<String, Integer> weights = Map.of("S1", 10, "S2", 90);
        Random first = new Random(42);
        Random second = new Random(42);
        for (int i = 0; i < 20; i++) {
            assertThat(RouteSelector.select(10, "NATIVE", "k", sources, weights,
                    Set.of(), Set.of(), false, first).selectedSource())
                    .isEqualTo(RouteSelector.select(10, "NATIVE", "k", sources, weights,
                            Set.of(), Set.of(), false, second).selectedSource());
        }
    }

    @Test
    void weight_zero_source_does_not_participate() {
        List<SourceSnapshot> sources = List.of(source("S1", "EFFECTIVE", 1000, nativeScene, 90, 1));
        RouteSelector.Selection result = RouteSelector.select(10, "NATIVE", "k", sources,
                Map.of("S1", 0), Set.of(), Set.of(), false, new Random(1));
        assertThat(result.ok()).isFalse();
        assertThat(result.noRouteReason()).isEqualTo("ALL_WEIGHT_ZERO");
        assertThat(result.eliminated()).extracting(e -> e.reason()).contains("WEIGHT_ZERO");
    }

    // ===== §8.1 第 5 步：成本仅同权重内作次序（B-22）=====

    @Test
    void sameWeightPicksLowestCost() {
        // 同权重档内两个号源，成本 10 vs 5 → 必选成本 5 的那个
        List<SourceSnapshot> sources = List.of(
                source("EXPENSIVE", "EFFECTIVE", 1000, nativeScene, 90, 10),
                source("CHEAP", "EFFECTIVE", 1000, nativeScene, 90, 5));
        RouteSelector.Selection result = RouteSelector.select(10, "NATIVE", "k", sources,
                Map.of("EXPENSIVE", 50, "CHEAP", 50), Set.of(), Set.of(), false,
                new Random(7));

        assertThat(result.ok()).isTrue();
        assertThat(result.selectedSource()).isEqualTo("CHEAP");
    }

    @Test
    void costNeverCrossesWeightTiers() {
        // 权重 90 成本 100 vs 权重 10 成本 1：成本不能跨档取胜。
        // 用固定种子跑 1000 轮统计——单次断言会被 10% 概率打翻。
        List<SourceSnapshot> sources = List.of(
                source("HIGH_WEIGHT", "EFFECTIVE", 1000, nativeScene, 90, 100),
                source("LOW_WEIGHT", "EFFECTIVE", 1000, nativeScene, 90, 1));
        Map<String, Integer> weights = Map.of("HIGH_WEIGHT", 90, "LOW_WEIGHT", 10);
        Random random = new Random(20261209);
        int high = 0;
        for (int i = 0; i < 1000; i++) {
            RouteSelector.Selection result = RouteSelector.select(10, "NATIVE", "k", sources,
                    weights, Set.of(), Set.of(), false, random);
            assertThat(result.ok()).isTrue();
            if ("HIGH_WEIGHT".equals(result.selectedSource())) {
                high++;
            }
        }
        // 跨档概率不变：≈90%，±3% 容差
        assertThat(high).isBetween(870, 930);
    }

    @Test
    void equalCostRandomWithinTier() {
        // 同权重同成本 → 档内随机，两个都应被选中过（不能固定偏向某一个）
        List<SourceSnapshot> sources = List.of(
                source("A", "EFFECTIVE", 1000, nativeScene, 90, 5),
                source("B", "EFFECTIVE", 1000, nativeScene, 90, 5));
        Map<String, Integer> weights = Map.of("A", 50, "B", 50);
        Random random = new Random(99);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < 200; i++) {
            seen.add(RouteSelector.select(10, "NATIVE", "k", sources, weights,
                    Set.of(), Set.of(), false, random).selectedSource());
        }
        assertThat(seen).containsExactlyInAnyOrder("A", "B");
    }

    @Test
    void negativeCostEliminated() {
        // 负成本 = 未配置的数据问题 → COST_INVALID（保留改造前行为）
        List<SourceSnapshot> sources = List.of(
                source("S1", "EFFECTIVE", 1000, nativeScene, 90, -1));
        RouteSelector.Selection result = RouteSelector.select(10, "NATIVE", "k", sources,
                Map.of("S1", 50), Set.of(), Set.of(), false, new Random(1));

        assertThat(result.ok()).isFalse();
        assertThat(result.noRouteReason()).isEqualTo("COST_INVALID");
    }

    @Test
    void negativeCostDoesNotEliminateTier() {
        // 关键：高档全负成本时【不退到低权重档】——让负成本退档等于让它参与淘汰，
        // 违反 §8.1 第 2284 行「不淘汰，只排序」。
        List<SourceSnapshot> sources = List.of(
                source("HIGH", "EFFECTIVE", 1000, nativeScene, 90, -1),
                source("LOW", "EFFECTIVE", 1000, nativeScene, 90, 1));
        Map<String, Integer> weights = Map.of("HIGH", 1000, "LOW", 1);
        Random random = new Random(5);
        int invalid = 0;
        int selectedLow = 0;
        for (int i = 0; i < 100; i++) {
            RouteSelector.Selection result = RouteSelector.select(10, "NATIVE", "k", sources,
                    weights, Set.of(), Set.of(), false, random);
            if (!result.ok() && "COST_INVALID".equals(result.noRouteReason())) {
                invalid++;
            }
            if ("LOW".equals(result.selectedSource())) {
                selectedLow++;
            }
        }
        // 绝大多数轮次命中高权重档并因负成本失败；低档只应在极少数扇区落错时才被选中
        assertThat(invalid).isGreaterThan(80);
        assertThat(selectedLow).isLessThan(20);
    }

    @Test
    void crossTierProbabilityUnchanged() {
        // 零回归判据：扇区累计逻辑未动，跨档概率必须与改造前一致（90:10）
        List<SourceSnapshot> sources = List.of(
                source("S1", "EFFECTIVE", 1000, nativeScene, 90, 1),
                source("S2", "EFFECTIVE", 1000, nativeScene, 90, 1));
        Map<String, Integer> weights = Map.of("S1", 90, "S2", 10);
        Random random = new Random(20261209);
        int s1 = 0;
        for (int i = 0; i < 1000; i++) {
            if ("S1".equals(RouteSelector.select(10, "NATIVE", "k", sources, weights,
                    Set.of(), Set.of(), false, random).selectedSource())) {
                s1++;
            }
        }
        assertThat(s1).isBetween(870, 930);
    }
}
