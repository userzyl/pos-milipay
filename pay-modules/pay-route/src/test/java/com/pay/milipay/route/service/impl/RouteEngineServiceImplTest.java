package com.pay.milipay.route.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.contracts.route.RouteApi;
import com.pay.milipay.route.repository.DegradeSwitchRepository;
import com.pay.milipay.route.repository.RouteRuleRepository;
import com.pay.milipay.route.repository.RouteWeightRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/** V-16：商户无绑定号源时返回独立原因码，不退化为 NO_ROUTE。 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RouteEngineServiceImplTest {

    @Mock private ChannelQueryApi channelQueryApi;
    @Mock private com.pay.milipay.contracts.merchant.MerchantQueryApi merchantQueryApi;
    @Mock private RouteWeightRepository weightMapper;
    @Mock private DegradeSwitchRepository degradeMapper;
    @Mock private RouteRuleRepository ruleMapper;
    @Mock private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.route.RouteGrayApi> grayProvider;
    @Mock private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.channel.ChannelMerchantMappingApi> mappingProvider;

    private RouteEngineServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new RouteEngineServiceImpl(channelQueryApi, merchantQueryApi, weightMapper,
                degradeMapper, ruleMapper, new ObjectMapper(), grayProvider, mappingProvider);
    }

    @Test
    void suspended_service_provider_returns_sp_suspended() {
        when(merchantQueryApi.find("T1", "M1")).thenReturn(java.util.Optional.of(
                new com.pay.milipay.contracts.merchant.MerchantQueryApi.MerchantSnapshot(
                        "M1", "T1", "SP9", "ACTIVE", "INDIRECT", "5411", "L1")));
        when(merchantQueryApi.spStatus("SP9")).thenReturn(java.util.Optional.of("DISABLED"));

        RouteApi.RouteDecision decision = service.decide(
                new RouteApi.RouteCommand("T1", "M1", "WXPAY", "NATIVE", "5411", 100, "KEY1"));

        assertThat(decision.ok()).isFalse();
        assertThat(decision.noRouteReason()).isEqualTo("SP_SUSPENDED");
    }

    @Test
    void no_bound_sources_returns_mch_not_bound() {
        when(channelQueryApi.availableSources("T1", "WXPAY", "NATIVE")).thenReturn(List.of());

        RouteApi.RouteDecision decision = service.decide(
                new RouteApi.RouteCommand("T1", "M1", "WXPAY", "NATIVE", "5411", 100, "KEY1"));

        assertThat(decision.ok()).isFalse();
        assertThat(decision.noRouteReason()).isEqualTo("MCH_NOT_BOUND");
        assertThat(decision.selectedSource()).isNull();
        assertThat(decision.eliminated()).isEmpty();
    }

    @Test
    void indirect_merchant_sources_are_queried_by_service_provider_no() {
        when(merchantQueryApi.find("T1", "M1")).thenReturn(java.util.Optional.of(
                new com.pay.milipay.contracts.merchant.MerchantQueryApi.MerchantSnapshot(
                        "M1", "T1", "SP9", "ACTIVE", "INDIRECT", "5411", "L1")));
        when(channelQueryApi.availableSources("SP9", "WXPAY", "NATIVE")).thenReturn(List.of());

        service.decide(new RouteApi.RouteCommand("T1", "M1", "WXPAY", "NATIVE", "5411", 100, "KEY1"));

        org.mockito.Mockito.verify(channelQueryApi).availableSources("SP9", "WXPAY", "NATIVE");
    }

    private ChannelQueryApi.SourceSnapshot source(String no, String channel) {
        return new ChannelQueryApi.SourceSnapshot(no, channel, "T1", "EFFECTIVE",
                100_000L, 30L, java.util.Set.of("NATIVE"), java.util.Set.of("NATIVE"), 90);
    }

    private com.pay.milipay.route.repository.model.RouteRulePO rule(String ruleNo, String targetJson) {
        com.pay.milipay.route.repository.model.RouteRulePO po =
                new com.pay.milipay.route.repository.model.RouteRulePO();
        po.ruleNo = ruleNo;
        po.priority = 1;
        po.targetJson = targetJson;
        po.status = "EFFECTIVE";
        return po;
    }

    private void stubRouting(List<ChannelQueryApi.SourceSnapshot> sources) {
        when(channelQueryApi.availableSources("T1", "WXPAY", "NATIVE")).thenReturn(sources);
        when(weightMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(degradeMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(ruleMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(
                rule("R1", "{\"sources\":[\"S1\"]}")));
    }

    private static boolean present(RouteApi.RouteDecision decision, String sourceNo) {
        return decision.eliminated().stream().anyMatch(e -> sourceNo.equals(e.sourceNo()));
    }

    @Test
    void grayAtFullStageAppliesRule() {
        stubRouting(List.of(source("S1", "WXPAY"), source("S2", "ALIPAY")));
        when(grayProvider.getIfAvailable()).thenReturn(() -> List.of(
                new com.pay.milipay.contracts.route.RouteGrayApi.GrayRule(
                        "R1", null, 10000, "RUNNING", "GR1")));

        RouteApi.RouteDecision decision = service.decide(new RouteApi.RouteCommand(
                "T1", "M1", "WXPAY", "NATIVE", "5411", 100, "KEY1"));

        assertThat(present(decision, "S1")).isTrue();
        assertThat(present(decision, "S2")).isFalse();
    }

    @Test
    void rolledBackGraySkipsRuleSoSourcesAreNotFiltered() {
        stubRouting(List.of(source("S1", "WXPAY"), source("S2", "ALIPAY")));
        when(grayProvider.getIfAvailable()).thenReturn(() -> List.of(
                new com.pay.milipay.contracts.route.RouteGrayApi.GrayRule(
                        "R1", null, 5000, "ROLLED_BACK", "GR1")));

        RouteApi.RouteDecision decision = service.decide(new RouteApi.RouteCommand(
                "T1", "M1", "WXPAY", "NATIVE", "5411", 100, "KEY1"));

        assertThat(present(decision, "S1")).isTrue();
        assertThat(present(decision, "S2")).isTrue();
    }

    @Test
    void grayBucketDecisionIsDeterministic() {
        stubRouting(List.of(source("S1", "WXPAY"), source("S2", "ALIPAY")));
        when(grayProvider.getIfAvailable()).thenReturn(() -> List.of(
                new com.pay.milipay.contracts.route.RouteGrayApi.GrayRule(
                        "R1", null, 100, "RUNNING", "GR1")));

        RouteApi.RouteCommand command = new RouteApi.RouteCommand(
                "T1", "M1", "WXPAY", "NATIVE", "5411", 100, "STABLE-KEY");
        RouteApi.RouteDecision first = service.decide(command);
        RouteApi.RouteDecision second = service.decide(command);

        assertThat(first.eliminated()).hasSameSizeAs(second.eliminated());
        assertThat(present(first, "S2")).isEqualTo(present(second, "S2"));
    }

    @Test
    void missingGovernApiKeepsCurrentBehavior() {
        stubRouting(List.of(source("S1", "WXPAY"), source("S2", "ALIPAY")));
        when(grayProvider.getIfAvailable()).thenReturn(null);

        RouteApi.RouteDecision decision = service.decide(new RouteApi.RouteCommand(
                "T1", "M1", "WXPAY", "NATIVE", "5411", 100, "KEY1"));

        assertThat(present(decision, "S1")).isTrue();
        assertThat(present(decision, "S2")).isFalse();
    }

    private void stubWeightedRouting(String ownerTenantId, int healthScore) {
        when(channelQueryApi.availableSources("T1", "WXPAY", "NATIVE")).thenReturn(List.of(
                new ChannelQueryApi.SourceSnapshot("S1", "WXPAY", ownerTenantId, "EFFECTIVE",
                        100_000L, 10L, java.util.Set.of("NATIVE"),
                        java.util.Set.of("NATIVE"), healthScore)));
        com.pay.milipay.route.repository.model.RouteWeightPO weight =
                new com.pay.milipay.route.repository.model.RouteWeightPO();
        weight.sourceNo = "S1";
        weight.weight = 100;
        weight.status = "EFFECTIVE";
        when(weightMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(weight));
        when(degradeMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(ruleMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
    }

    @Test
    void decisionCarriesSelectedSourceOwnerTenantId() {
        stubWeightedRouting("SP9", 90);

        RouteApi.RouteDecision decision = service.decide(new RouteApi.RouteCommand(
                "T1", "M1", "WXPAY", "NATIVE", "5411", 100, "KEY1"));

        assertThat(decision.ok()).isTrue();
        assertThat(decision.selectedSourceOwnerTenantId()).isEqualTo("SP9");
    }

    @Test
    void zeroHealthSourceIsStillSelectable() {
        // M01：健康分只展示，不参与淘汰
        stubWeightedRouting("SP9", 0);

        RouteApi.RouteDecision decision = service.decide(new RouteApi.RouteCommand(
                "T1", "M1", "WXPAY", "NATIVE", "5411", 100, "KEY1"));

        assertThat(decision.ok()).isTrue();
        assertThat(decision.selectedSource()).isEqualTo("S1");
    }

    /** P1-23：未装配台账（单测/过渡）时跳过过滤，保持既有行为。 */
    @Test
    void mappingFilterIsSkippedWhenMappingApiNotAssembled() {
        stubWeightedRouting("SP9", 90);

        RouteApi.RouteDecision decision = service.decide(new RouteApi.RouteCommand(
                "T1", "M1", "WXPAY", "NATIVE", "5411", 100, "KEY1"));

        assertThat(decision.ok()).isTrue();
        assertThat(decision.selectedSource()).isEqualTo("S1");
        assertThat(decision.eliminated()).noneMatch(e -> "MAPPING".equals(e.step()));
    }

    /** P1-23：无 ACTIVE 台账的号源不参选，淘汰原因 MAPPING/MAPPING_NOT_ACTIVE。 */
    @Test
    void sourcesWithoutActiveMappingAreEliminated() {
        com.pay.milipay.contracts.channel.ChannelMerchantMappingApi mappingApi =
                org.mockito.Mockito.mock(com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.class);
        when(mappingApi.findActive("T1", "M1", "WXPAY", "S1")).thenReturn(java.util.Optional.of(
                new com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.MappingSnapshot(
                        "T1", "M1", "SP9", "WXPAY", "S1", "CM1", null, null,
                        "REPORTED", null, java.util.Set.of("NATIVE"), null, "ACTIVE",
                        null, null, null)));
        // S2 未 stub → findActive 返回 empty（无 ACTIVE 台账）
        when(mappingProvider.getIfAvailable()).thenReturn(mappingApi);
        when(channelQueryApi.availableSources("T1", "WXPAY", "NATIVE")).thenReturn(List.of(
                source("S1", "WXPAY"), source("S2", "WXPAY")));
        when(weightMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(degradeMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(ruleMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());

        RouteApi.RouteDecision decision = service.decide(new RouteApi.RouteCommand(
                "T1", "M1", "WXPAY", "NATIVE", "5411", 100, "KEY1"));

        assertThat(decision.eliminated()).extracting(e -> e.step() + ":" + e.sourceNo())
                .contains("MAPPING:S2")
                .doesNotContain("MAPPING:S1");
    }

    /** P1-23：有 ACTIVE 台账的号源仍可被选中（过滤不误伤）。 */
    @Test
    void sourcesWithActiveMappingRemainSelectable() {
        com.pay.milipay.contracts.channel.ChannelMerchantMappingApi mappingApi =
                org.mockito.Mockito.mock(com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.class);
        when(mappingApi.findActive("T1", "M1", "WXPAY", "S1")).thenReturn(java.util.Optional.of(
                new com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.MappingSnapshot(
                        "T1", "M1", "SP9", "WXPAY", "S1", "CM1", null, null,
                        "REPORTED", null, java.util.Set.of("NATIVE"), null, "ACTIVE",
                        null, null, null)));
        when(mappingProvider.getIfAvailable()).thenReturn(mappingApi);
        stubWeightedRouting("SP9", 90);

        RouteApi.RouteDecision decision = service.decide(new RouteApi.RouteCommand(
                "T1", "M1", "WXPAY", "NATIVE", "5411", 100, "KEY1"));

        assertThat(decision.ok()).isTrue();
        assertThat(decision.selectedSource()).isEqualTo("S1");
    }

    /** P1-24 ②：ALIPAY 候选令牌不可用被淘汰（TOKEN/TOKEN_INVALID）。 */
    @Test
    void alipaySourcesWithoutUsableTokenAreEliminated() {
        com.pay.milipay.contracts.channel.ChannelMerchantMappingApi mappingApi =
                org.mockito.Mockito.mock(com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.class);
        when(mappingApi.findActive("T1", "M1", "ALIPAY", "S2")).thenReturn(java.util.Optional.of(
                new com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.MappingSnapshot(
                        "T1", "M1", "SP9", "ALIPAY", "S2", null, null, "2026001",
                        "REPORTED", null, java.util.Set.of("NATIVE"), "tok", "REVOKED",
                        null, null, null)));
        when(mappingApi.hasUsableToken("T1", "M1", "ALIPAY", "S2")).thenReturn(false);
        when(mappingProvider.getIfAvailable()).thenReturn(mappingApi);
        when(channelQueryApi.availableSources("T1", "ALIPAY", "NATIVE")).thenReturn(List.of(
                source("S2", "ALIPAY")));
        stubPlainRouting("S2");

        RouteApi.RouteDecision decision = service.decide(new RouteApi.RouteCommand(
                "T1", "M1", "ALIPAY", "NATIVE", "5411", 100, "KEY1"));

        assertThat(decision.ok()).isFalse();
        assertThat(decision.eliminated())
                .extracting(e -> e.step() + ":" + e.reason() + ":" + e.sourceNo())
                .contains("TOKEN:TOKEN_INVALID:S2");
    }

    /** P1-24 ②：WXPAY 候选无令牌概念，不受令牌淘汰影响；同批 ALIPAY 淘汰不误伤。 */
    @Test
    void tokenFilterOnlyAffectsAlipayCandidates() {
        com.pay.milipay.contracts.channel.ChannelMerchantMappingApi mappingApi =
                org.mockito.Mockito.mock(com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.class);
        when(mappingApi.findActive("T1", "M1", "WXPAY", "S1")).thenReturn(java.util.Optional.of(
                new com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.MappingSnapshot(
                        "T1", "M1", "SP9", "WXPAY", "S1", "CM1", null, null,
                        "REPORTED", null, java.util.Set.of("NATIVE"), null, "ACTIVE",
                        null, null, null)));
        when(mappingApi.findActive("T1", "M1", "ALIPAY", "S2")).thenReturn(java.util.Optional.of(
                new com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.MappingSnapshot(
                        "T1", "M1", "SP9", "ALIPAY", "S2", null, null, "2026001",
                        "REPORTED", null, java.util.Set.of("NATIVE"), "tok", "REVOKED",
                        null, null, null)));
        when(mappingApi.hasUsableToken("T1", "M1", "ALIPAY", "S2")).thenReturn(false);
        when(mappingProvider.getIfAvailable()).thenReturn(mappingApi);
        when(channelQueryApi.availableSources("T1", "WXPAY", "NATIVE")).thenReturn(List.of(
                source("S1", "WXPAY"), source("S2", "ALIPAY")));
        stubPlainRouting("S1", "S2");

        RouteApi.RouteDecision decision = service.decide(new RouteApi.RouteCommand(
                "T1", "M1", "WXPAY", "NATIVE", "5411", 100, "KEY1"));

        assertThat(decision.ok()).isTrue();
        assertThat(decision.selectedSource()).isEqualTo("S1");
        assertThat(decision.eliminated())
                .extracting(e -> e.step() + ":" + e.reason() + ":" + e.sourceNo())
                .contains("TOKEN:TOKEN_INVALID:S2");
    }

    /** P1-24 ②：台账契约未装配（单测/过渡）时跳过令牌淘汰，保持既有行为。 */
    @Test
    void tokenFilterIsSkippedWhenMappingApiNotAssembled() {
        when(mappingProvider.getIfAvailable()).thenReturn(null);
        when(channelQueryApi.availableSources("T1", "ALIPAY", "NATIVE")).thenReturn(List.of(
                source("S2", "ALIPAY")));
        stubPlainRouting("S2");

        RouteApi.RouteDecision decision = service.decide(new RouteApi.RouteCommand(
                "T1", "M1", "ALIPAY", "NATIVE", "5411", 100, "KEY1"));

        assertThat(decision.ok()).isTrue();
        assertThat(decision.selectedSource()).isEqualTo("S2");
        assertThat(decision.eliminated()).noneMatch(e -> "TOKEN".equals(e.step()));
    }

    /** 无规则/无降级、候选按权重 100 均匀参与选择的公共桩（按号源返回权重）。 */
    private void stubPlainRouting(String... sourceNos) {
        when(weightMapper.selectList(org.mockito.ArgumentMatchers.any())).thenAnswer(inv -> {
            java.util.List<com.pay.milipay.route.repository.model.RouteWeightPO> rows =
                    new java.util.ArrayList<>();
            for (String no : sourceNos) {
                com.pay.milipay.route.repository.model.RouteWeightPO w =
                        new com.pay.milipay.route.repository.model.RouteWeightPO();
                w.sourceNo = no;
                w.weight = 100;
                w.status = "EFFECTIVE";
                rows.add(w);
            }
            return rows;
        });
        when(degradeMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(ruleMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
    }

    // ===== S02：规则/权重版本化（effective_from<=now 取每 key 最新生效行） =====

    private com.pay.milipay.route.repository.model.RouteRulePO versionedRule(long id, String ruleNo,
            String version, java.time.LocalDateTime effectiveFrom, String targetJson) {
        com.pay.milipay.route.repository.model.RouteRulePO po =
                new com.pay.milipay.route.repository.model.RouteRulePO();
        po.id = id;
        po.ruleNo = ruleNo;
        po.priority = 1;
        po.targetJson = targetJson;
        po.version = version;
        po.effectiveFrom = effectiveFrom;
        po.status = "EFFECTIVE";
        return po;
    }

    private com.pay.milipay.route.repository.model.RouteWeightPO versionedWeight(long id,
            String sourceNo, int weight, String version, java.time.LocalDateTime effectiveFrom) {
        com.pay.milipay.route.repository.model.RouteWeightPO po =
                new com.pay.milipay.route.repository.model.RouteWeightPO();
        po.id = id;
        po.sourceNo = sourceNo;
        po.weight = weight;
        po.version = version;
        po.effectiveFrom = effectiveFrom;
        po.status = "EFFECTIVE";
        return po;
    }

    private void stubDegradesEmpty() {
        when(degradeMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
    }

    /** 新版本未到生效时刻：决策按旧版本执行，旧目标仍命中、新目标不生效。 */
    @Test
    void futureEffectiveRuleVersionDoesNotTakeEffectOldVersionStillHits() {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        when(channelQueryApi.availableSources("T1", "WXPAY", "NATIVE")).thenReturn(List.of(
                source("S1", "WXPAY"), source("S2", "WXPAY")));
        when(weightMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(
                versionedWeight(1, "S1", 100, "W5", now.minusHours(1))));
        stubDegradesEmpty();
        when(ruleMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(
                versionedRule(1, "R1", "V1", now.minusHours(1), "{\"sources\":[\"S1\"]}"),
                versionedRule(2, "R1", "V2", now.plusHours(1), "{\"sources\":[\"S2\"]}")));

        RouteApi.RouteDecision decision = service.decide(new RouteApi.RouteCommand(
                "T1", "M1", "WXPAY", "NATIVE", "5411", 100, "KEY1"));

        // V1 仍生效：S1 保留并按权重选中；S2 被 V1 目标集合收敛掉（不在淘汰明细，属规则过滤）
        assertThat(decision.ok()).isTrue();
        assertThat(decision.selectedSource()).isEqualTo("S1");
        assertThat(present(decision, "S2")).isFalse();
        assertThat(decision.ruleVersion()).isEqualTo("V1");
    }

    /** 同 key 新版本已生效：旧版本不再命中，新版本目标接管决策。 */
    @Test
    void supersededRuleVersionReplacesOldTarget() {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        when(channelQueryApi.availableSources("T1", "WXPAY", "NATIVE")).thenReturn(List.of(
                source("S1", "WXPAY"), source("S2", "WXPAY")));
        when(weightMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(
                versionedWeight(1, "S2", 100, "W5", now.minusHours(1))));
        stubDegradesEmpty();
        when(ruleMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(
                versionedRule(1, "R1", "V1", now.minusHours(2), "{\"sources\":[\"S1\"]}"),
                versionedRule(2, "R1", "V2", now.minusHours(1), "{\"sources\":[\"S2\"]}")));

        RouteApi.RouteDecision decision = service.decide(new RouteApi.RouteCommand(
                "T1", "M1", "WXPAY", "NATIVE", "5411", 100, "KEY1"));

        // V2 已生效：S1 不再命中（被过滤），S2 成为唯一候选
        assertThat(decision.ok()).isTrue();
        assertThat(decision.selectedSource()).isEqualTo("S2");
        assertThat(present(decision, "S1")).isFalse();
        assertThat(decision.ruleVersion()).isEqualTo("V2");
    }

    /** 决策可解释三要素：规则版本、权重版本、成本快照（bp）随决策返回。 */
    @Test
    void decisionCarriesRuleWeightVersionsAndCostBp() {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        when(channelQueryApi.availableSources("T1", "WXPAY", "NATIVE")).thenReturn(List.of(
                source("S1", "WXPAY")));
        when(weightMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(
                versionedWeight(1, "S1", 100, "W7", now.minusHours(1))));
        stubDegradesEmpty();
        when(ruleMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(
                versionedRule(1, "R1", "V3", now.minusHours(1), "{\"sources\":[\"S1\"]}")));
        when(channelQueryApi.currentCost("WXPAY", "S1")).thenReturn(java.util.Optional.of(
                new ChannelQueryApi.CostSnapshot("WXPAY", "S1", "CV1", "T1", now, 25)));

        RouteApi.RouteDecision decision = service.decide(new RouteApi.RouteCommand(
                "T1", "M1", "WXPAY", "NATIVE", "5411", 100, "KEY1"));

        assertThat(decision.ok()).isTrue();
        assertThat(decision.ruleVersion()).isEqualTo("V3");
        assertThat(decision.weightVersion()).isEqualTo("W7");
        assertThat(decision.costBp()).isEqualTo(25);
    }

    /** 同号源多版本权重：只有最新生效行参与决策（旧版本不再命中）。 */
    @Test
    void latestEffectiveWeightRowWinsPerSource() {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        when(channelQueryApi.availableSources("T1", "WXPAY", "NATIVE")).thenReturn(List.of(
                source("S1", "WXPAY")));
        when(weightMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(
                versionedWeight(1, "S1", 10, "W1", now.minusHours(2)),
                versionedWeight(2, "S1", 90, "W2", now.minusHours(1))));
        stubDegradesEmpty();
        when(ruleMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());

        RouteApi.RouteDecision decision = service.decide(new RouteApi.RouteCommand(
                "T1", "M1", "WXPAY", "NATIVE", "5411", 100, "KEY1"));

        assertThat(decision.ok()).isTrue();
        assertThat(decision.selectedSource()).isEqualTo("S1");
        assertThat(decision.totalWeight()).isEqualTo(90);
        assertThat(decision.weightVersion()).isEqualTo("W2");
    }
}
