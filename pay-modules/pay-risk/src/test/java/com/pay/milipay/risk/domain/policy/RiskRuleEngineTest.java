package com.pay.milipay.risk.domain.policy;

import com.pay.milipay.risk.*;
import com.pay.milipay.risk.service.*;
import com.pay.milipay.risk.repository.*;
import com.pay.milipay.risk.repository.model.*;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.contracts.risk.RiskApi;
import com.pay.milipay.contracts.risk.RiskApi.RiskRequest;
import com.pay.milipay.risk.domain.support.RiskHash;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class RiskRuleEngineTest {

    private final RiskRuleEngine engine = new RiskRuleEngine(new ObjectMapper());
    private final LocalDateTime now = LocalDateTime.of(2026, 12, 4, 10, 0);

    private RiskRequest request(long amount, int freq, String region, String ipHash, String deviceHash,
                                LocalDateTime occurAt) {
        return new RiskRequest("T0001", "M0001", "P0001", "NATIVE", amount, region, ipHash,
                deviceHash, occurAt, freq);
    }

    private RiskRuleEngine.RuleView rule(String no, String dimension, String json, String action,
                                         int priority, String status, LocalDateTime from) {
        return new RiskRuleEngine.RuleView(no, "v1", dimension, json, action, priority, from, status);
    }

    private RiskRuleEngine.ListView list(String no, String type, String objectType, String hash,
                                         String scope, String tenantId) {
        return new RiskRuleEngine.ListView(no, type, objectType, hash, scope, tenantId,
                now.minusDays(1), null, "ACTIVE");
    }

    @Test
    void black_list_blocks_and_hit_is_recorded() {
        RiskRuleEngine.Evaluation result = engine.evaluate(
                request(100, 1, null, null, null, now), List.of(),
                List.of(list("L1", "BLACK", "MCH", RiskHash.sha256Hex("M0001"), "PLATFORM", null)), now);

        assertThat(result.decision()).isEqualTo(RiskApi.DECISION_REJECT);
        assertThat(result.hits()).singleElement()
                .satisfies(h -> assertThat(h.ruleVersion()).isEqualTo(RiskApi.LIST_VERSION));
    }

    @Test
    void white_list_overrides_black_but_keeps_both_hits_for_audit() {
        RiskRuleEngine.Evaluation result = engine.evaluate(
                request(100, 1, null, null, null, now), List.of(),
                List.of(list("L1", "BLACK", "MCH", RiskHash.sha256Hex("M0001"), "PLATFORM", null),
                        list("L2", "WHITE", "MCH", RiskHash.sha256Hex("M0001"), "PLATFORM", null)), now);

        assertThat(result.decision()).isEqualTo(RiskApi.DECISION_PASS);
        assertThat(result.hits()).hasSize(2);
    }

    @Test
    void amount_rule_hits_and_block_beats_review_regardless_of_priority() {
        List<RiskRuleEngine.RuleView> rules = List.of(
                rule("R1", "AMOUNT", "{\"op\":\"GTE\",\"value\":10000}", "REVIEW", 1, "EFFECTIVE", now.minusDays(1)),
                rule("R2", "FREQ", "{\"op\":\"GT\",\"value\":5}", "BLOCK", 2, "EFFECTIVE", now.minusDays(1)));
        RiskRuleEngine.Evaluation result = engine.evaluate(
                request(20000, 9, null, null, null, now), rules, List.of(), now);

        assertThat(result.decision()).isEqualTo(RiskApi.DECISION_REJECT);
        assertThat(result.hits()).extracting(RiskApi.Hit::ruleNo).containsExactlyInAnyOrder("R1", "R2");
    }

    @Test
    void review_rule_requires_manual_queue() {
        RiskRuleEngine.Evaluation result = engine.evaluate(
                request(20000, 1, null, null, null, now),
                List.of(rule("R1", "AMOUNT", "{\"op\":\"GT\",\"value\":100}", "REVIEW", 1,
                        "EFFECTIVE", now.minusDays(1))), List.of(), now);

        assertThat(result.decision()).isEqualTo(RiskApi.DECISION_REVIEW);
    }

    @Test
    void expired_or_future_rules_are_ignored() {
        List<RiskRuleEngine.RuleView> rules = List.of(
                rule("R1", "AMOUNT", "{\"op\":\"GT\",\"value\":1}", "BLOCK", 1, "EXPIRED", now.minusDays(2)),
                rule("R2", "AMOUNT", "{\"op\":\"GT\",\"value\":1}", "BLOCK", 1, "EFFECTIVE", now.plusDays(1)));
        RiskRuleEngine.Evaluation result = engine.evaluate(
                request(20000, 1, null, null, null, now), rules, List.of(), now);

        assertThat(result.decision()).isEqualTo(RiskApi.DECISION_PASS);
        assertThat(result.hits()).isEmpty();
    }

    @Test
    void invalid_condition_fails_closed_to_review() {
        RiskRuleEngine.Evaluation result = engine.evaluate(
                request(20000, 1, null, null, null, now),
                List.of(rule("R1", "AMOUNT", "not-json", "BLOCK", 1, "EFFECTIVE", now.minusDays(1))),
                List.of(), now);

        assertThat(result.decision()).isEqualTo(RiskApi.DECISION_REVIEW);
        assertThat(result.hits()).singleElement()
                .satisfies(h -> assertThat(h.hitValue()).isEqualTo("INVALID_RULE"));
    }

    @Test
    void unknown_dimension_fails_closed_to_review() {
        RiskRuleEngine.Evaluation result = engine.evaluate(
                request(20000, 1, null, null, null, now),
                List.of(rule("R1", "UNKNOWN", "{\"op\":\"EQ\",\"value\":1}", "BLOCK", 1,
                        "EFFECTIVE", now.minusDays(1))), List.of(), now);

        assertThat(result.decision()).isEqualTo(RiskApi.DECISION_REVIEW);
    }

    @Test
    void tenant_scoped_list_does_not_leak_to_other_tenant() {
        RiskRuleEngine.Evaluation result = engine.evaluate(
                request(100, 1, null, null, null, now), List.of(),
                List.of(list("L1", "BLACK", "MCH", RiskHash.sha256Hex("M0001"), "TENANT", "T9999")), now);

        assertThat(result.decision()).isEqualTo(RiskApi.DECISION_PASS);
        assertThat(result.hits()).isEmpty();
    }

    @Test
    void ip_and_device_lists_match_precomputed_hash() {
        RiskRuleEngine.Evaluation result = engine.evaluate(
                request(100, 1, null, "iphash", "devhash", now), List.of(),
                List.of(list("L1", "WATCH", "IP", "iphash", "PLATFORM", null),
                        list("L2", "WATCH", "DEVICE", "devhash", "PLATFORM", null)), now);

        assertThat(result.decision()).isEqualTo(RiskApi.DECISION_REVIEW);
        assertThat(result.hits()).hasSize(2);
    }

    @Test
    void time_window_supports_cross_midnight_range() {
        RiskRuleEngine.RuleView night = rule("R1", "TIME", "{\"op\":\"BETWEEN\",\"value\":22,\"value2\":6}",
                "REVIEW", 1, "EFFECTIVE", now.minusDays(1));

        RiskRuleEngine.Evaluation hit = engine.evaluate(
                request(100, 1, null, null, null, LocalDateTime.of(2026, 12, 4, 23, 30)),
                List.of(night), List.of(), now);
        RiskRuleEngine.Evaluation miss = engine.evaluate(
                request(100, 1, null, null, null, LocalDateTime.of(2026, 12, 4, 12, 0)),
                List.of(night), List.of(), now);

        assertThat(hit.decision()).isEqualTo(RiskApi.DECISION_REVIEW);
        assertThat(miss.decision()).isEqualTo(RiskApi.DECISION_PASS);
    }

    @Test
    void missing_tenant_is_rejected() {
        RiskRequest noTenant = new RiskRequest(null, "M0001", null, null, 100, null, null, null, now, 0);
        RiskRuleEngine.Evaluation result = engine.evaluate(noTenant, List.of(), List.of(), now);

        assertThat(result.decision()).isEqualTo(RiskApi.DECISION_REJECT);
    }
}
