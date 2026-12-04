package com.pay.milipay.route;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.contracts.channel.ChannelQueryApi.SourceSnapshot;
import com.pay.milipay.route.service.RouteSelector;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RouteSelectorTest {

    private SourceSnapshot source(String no, String status, long quota, Set<String> scenes,
                                  int health, long cost) {
        return new SourceSnapshot(no, "WXPAY", "SP0001", status, quota, cost, scenes,
                Set.of("SUPPORT_REFUND"), health);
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
                Map.of("S1", 100, "S2", 100), Set.of(), Set.of(), false, 60);

        assertThat(result.ok()).isTrue();
        assertThat(result.selectedSource()).isIn("S1", "S2");
        assertThat(result.candidates()).hasSize(2);
        assertThat(result.eliminated()).extracting(e -> e.sourceNo() + ":" + e.step())
                .contains("S3:LIMIT", "S4:SCENE", "S5:STATUS");
    }

    @Test
    void no_route_reason_distinguishes_quota_scene_weight_and_degrade() {
        List<SourceSnapshot> quota = List.of(source("S1", "EFFECTIVE", 10, nativeScene, 90, 1));
        assertThat(RouteSelector.select(100, "NATIVE", "k", quota,
                Map.of("S1", 50), Set.of(), Set.of(), false, 60).noRouteReason())
                .isEqualTo("ALL_QUOTA_EXHAUSTED");

        List<SourceSnapshot> scene = List.of(source("S1", "EFFECTIVE", 1000, Set.of("QR"), 90, 1));
        assertThat(RouteSelector.select(100, "NATIVE", "k", scene,
                Map.of("S1", 50), Set.of(), Set.of(), false, 60).noRouteReason())
                .isEqualTo("ALL_SCENE_NOT_OPEN");

        List<SourceSnapshot> weight = List.of(source("S1", "EFFECTIVE", 1000, nativeScene, 90, 1));
        assertThat(RouteSelector.select(100, "NATIVE", "k", weight,
                Map.of("S1", 0), Set.of(), Set.of(), false, 60).noRouteReason())
                .isEqualTo("ALL_WEIGHT_ZERO");

        assertThat(RouteSelector.select(100, "NATIVE", "k", weight,
                Map.of("S1", 50), Set.of(), Set.of("WXPAY"), false, 60).noRouteReason())
                .isEqualTo("ALL_CHANNEL_UNAVAILABLE");
    }

    @Test
    void weighted_selection_is_deterministic_for_same_request_key() {
        List<SourceSnapshot> sources = List.of(
                source("S1", "EFFECTIVE", 1000, nativeScene, 90, 1),
                source("S2", "EFFECTIVE", 1000, nativeScene, 90, 1));
        Map<String, Integer> weights = Map.of("S1", 10, "S2", 90);
        String first = RouteSelector.select(10, "NATIVE", "same-key", sources, weights,
                Set.of(), Set.of(), false, 60).selectedSource();
        for (int i = 0; i < 5; i++) {
            assertThat(RouteSelector.select(10, "NATIVE", "same-key", sources, weights,
                    Set.of(), Set.of(), false, 60).selectedSource()).isEqualTo(first);
        }
    }
}
