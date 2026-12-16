package com.pay.milipay.route.service.impl;

import com.pay.milipay.route.repository.Query;
import com.pay.milipay.route.domain.policy.RouteSelector;
import com.pay.milipay.route.service.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.contracts.channel.ChannelMerchantMappingApi;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.contracts.channel.ChannelQueryApi.SourceSnapshot;
import com.pay.milipay.contracts.route.RouteApi;
import com.pay.milipay.contracts.route.RouteGrayApi;
import com.pay.milipay.route.repository.model.DegradeSwitchPO;
import com.pay.milipay.route.repository.model.RouteRulePO;
import com.pay.milipay.route.repository.model.RouteWeightPO;
import com.pay.milipay.route.repository.DegradeSwitchRepository;
import com.pay.milipay.route.repository.RouteRuleRepository;
import com.pay.milipay.route.repository.RouteWeightRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 路由引擎：从 ChannelQueryApi 取号源快照，叠加权重/降级/规则后调用 RouteSelector。
 * 不写交易表；决策日志由 trade 同事务写入。
 */
@Service
@ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
public class RouteEngineServiceImpl implements RouteEngineService, RouteApi {

    private static final Logger log = LoggerFactory.getLogger(RouteEngineServiceImpl.class);

    private final ChannelQueryApi channelQueryApi;
    private final com.pay.milipay.contracts.merchant.MerchantQueryApi merchantQueryApi;
    private final RouteWeightRepository weightMapper;
    private final DegradeSwitchRepository degradeMapper;
    private final RouteRuleRepository ruleMapper;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<RouteGrayApi> grayApiProvider;
    /** P1-23：商户×渠道×号源台账；未装配（单测/过渡）时跳过台账过滤并告警。 */
    private final ObjectProvider<com.pay.milipay.contracts.channel.ChannelMerchantMappingApi>
            mappingApiProvider;
    /** P1-24 ②：台账契约未装配时只告警一次，避免路由高频日志刷屏。 */
    private final java.util.concurrent.atomic.AtomicBoolean tokenFilterWarned =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    public RouteEngineServiceImpl(ChannelQueryApi channelQueryApi,
                              com.pay.milipay.contracts.merchant.MerchantQueryApi merchantQueryApi,
                              RouteWeightRepository weightMapper,
                              DegradeSwitchRepository degradeMapper, RouteRuleRepository ruleMapper,
                              ObjectMapper objectMapper,
                              ObjectProvider<RouteGrayApi> grayApiProvider,
                              ObjectProvider<com.pay.milipay.contracts.channel.ChannelMerchantMappingApi>
                                      mappingApiProvider) {
        this.channelQueryApi = channelQueryApi;
        this.merchantQueryApi = merchantQueryApi;
        this.weightMapper = weightMapper;
        this.degradeMapper = degradeMapper;
        this.ruleMapper = ruleMapper;
        this.objectMapper = objectMapper;
        this.grayApiProvider = grayApiProvider;
        this.mappingApiProvider = mappingApiProvider;
    }

    @Override
    public RouteDecision decide(RouteCommand command) {
        long start = System.nanoTime();
        // M-01：号源按 owner_tenant_id = 服务商号取；直连（sp_no=0/空）回退到租户自身。
        String ownerTenantId = command.tenantId();
        String spNo = null;
        if (merchantQueryApi != null) {
            spNo = merchantQueryApi.find(command.tenantId(), command.mchNo())
                    .map(com.pay.milipay.contracts.merchant.MerchantQueryApi.MerchantSnapshot::spNo)
                    .orElse(null);
            if (spNo != null && !spNo.isBlank() && !"0".equals(spNo)) {
                ownerTenantId = spNo;
            }
        }
        // F08：服务商停用/清退后，名下号源退出路由。
        if (spNo != null && !spNo.isBlank() && !"0".equals(spNo) && merchantQueryApi != null) {
            String spStatus = merchantQueryApi.spStatus(spNo).orElse(null);
            if (spStatus != null && !"ENABLED".equalsIgnoreCase(spStatus)) {
                return new RouteDecision(false, null, null, "SP_SUSPENDED",
                        List.of(), List.of(), 0L, (System.nanoTime() - start) / 1_000_000L);
            }
        }
        List<SourceSnapshot> bound = channelQueryApi.availableSources(
                ownerTenantId, command.channelCode(), command.scene());
        if (bound.isEmpty()) {
            // S01 ⑥：维护窗口导致号源被过滤时，给出"渠道维护"而不是"商户无绑定"。
            if (command.channelCode() != null && !command.channelCode().isBlank()
                    && channelQueryApi.maintenanceActive(command.channelCode())) {
                return new RouteDecision(false, null, null, "CHANNEL_MAINTAIN",
                        List.of(), List.of(), 0L, (System.nanoTime() - start) / 1_000_000L);
            }
            // V-16：号源按 owner_tenant_id 归属商户/租户，为空即"商户无绑定号源"；
            // 不能再退化为规则/权重阶段的 NO_ROUTE（仓内无独立商户-号源绑定表，归属即绑定）。
            return new RouteDecision(false, null, null, "MCH_NOT_BOUND",
                    List.of(), List.of(), 0L, (System.nanoTime() - start) / 1_000_000L);
        }
        // S02：规则/权重按"当前时刻生效版本"参与决策（effective_from<=now，同 key 取最新生效行）。
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        RuleFilter ruleFilter = applyRules(bound, command, ownerTenantId, now);
        List<SourceSnapshot> sources = ruleFilter.sources();

        Map<String, Integer> weights = new HashMap<>();
        Map<String, RouteWeightPO> effectiveWeights = new HashMap<>();
        for (RouteWeightPO w : latestPerKey(weightMapper.selectList(new Query<RouteWeightPO>()
                .eq("status", "EFFECTIVE")), w -> w.sourceNo, now)) {
            weights.put(w.sourceNo, w.weight);
            effectiveWeights.put(w.sourceNo, w);
        }

        Set<String> degradedSources = new HashSet<>();
        Set<String> degradedChannels = new HashSet<>();
        boolean global = false;
        for (DegradeSwitchPO d : degradeMapper.selectList(
                new Query<DegradeSwitchPO>().isNull("recovered_at"))) {
            switch (d.scopeType) {
                case "GLOBAL" -> global = true;
                case "CHANNEL" -> degradedChannels.add(d.scopeValue);
                case "SOURCE" -> degradedSources.add(d.scopeValue);
                default -> { }
            }
        }

        // P1-23：台账过滤在可用性四条件（状态/额度/场景/权重）之外、归属解析之后独立成闸。
        List<RouteApi.Elimination> mappingEliminated = new ArrayList<>();
        sources = filterByMapping(sources, command, mappingEliminated);

        // P1-24 ②（S02 路由第 1 步令牌淘汰）：ALIPAY 候选按商户台账令牌可用性淘汰；
        // 与 P1-23 台账过滤步并存，未装配（单测/过渡期）时跳过并 warn，不重排其它逻辑。
        List<RouteApi.Elimination> tokenEliminated = new ArrayList<>();
        sources = filterByUsableToken(sources, command, tokenEliminated);

        RouteSelector.Selection selection = RouteSelector.select(command.amountFen(), command.scene(),
                command.requestKey(), sources, weights, degradedSources, degradedChannels, global);
        List<RouteApi.Elimination> eliminated =
                new ArrayList<>(mappingEliminated);
        eliminated.addAll(tokenEliminated);
        eliminated.addAll(selection.eliminated());
        SourceSnapshot selected = sources.stream()
                .filter(s -> s.sourceNo().equals(selection.selectedSource()))
                .findFirst().orElse(null);
        String selectedChannel = selected == null ? null : selected.channelCode();
        // M02：回填选中号源的归属租户，下单按该租户取凭证（不允许回落商户租户）
        String selectedOwnerTenantId = selected == null ? null : selected.ownerTenantId();
        // S02：决策可解释三要素——规则版本、权重版本、成本快照（bp）；未命中时为 null，旧字段不动。
        String ruleVersion = ruleFilter.primaryRuleVersion();
        RouteWeightPO selectedWeight = selection.selectedSource() == null
                ? null : effectiveWeights.get(selection.selectedSource());
        return new RouteDecision(selection.ok(), selection.selectedSource(), selectedChannel,
                selection.noRouteReason(), selection.candidates(), eliminated,
                selection.totalWeight(), (System.nanoTime() - start) / 1_000_000L,
                selectedOwnerTenantId, ruleVersion,
                selectedWeight == null ? null : selectedWeight.version, selectedCostBp(selected));
    }

    /** S02：选中号源的成本快照（bp）。查询异常/未装配按 null 处理，只影响日志不影响决策。 */
    private Integer selectedCostBp(SourceSnapshot selected) {
        if (selected == null) {
            return null;
        }
        try {
            return channelQueryApi.currentCost(selected.channelCode(), selected.sourceNo())
                    .map(com.pay.milipay.contracts.channel.ChannelQueryApi.CostSnapshot::costBp)
                    .orElse(null);
        } catch (RuntimeException e) {
            log.warn("route cost snapshot query failed, skip costBp in decision log: source={}",
                    selected.sourceNo(), e);
            return null;
        }
    }

    /**
     * P1-23（09 §9.2）：候选按台账过滤——商户在该号源无 ACTIVE 台账即不参选。
     * 属独立闸门，不并入可用性四条件交集；未装配（单测/过渡期）时跳过过滤并告警，
     * 保持既有行为，不因台账缺失把路由整体打挂。
     */
    private List<SourceSnapshot> filterByMapping(List<SourceSnapshot> sources,
                                                 RouteCommand command,
                                                 List<RouteApi.Elimination> eliminatedOut) {
        if (sources.isEmpty()) {
            return sources;
        }
        com.pay.milipay.contracts.channel.ChannelMerchantMappingApi mappingApi =
                mappingApiProvider == null ? null : mappingApiProvider.getIfAvailable();
        if (mappingApi == null) {
            log.warn("channel merchant mapping api not assembled, skip mapping filter: mch={}",
                    command.mchNo());
            return sources;
        }
        List<SourceSnapshot> kept = new ArrayList<>();
        for (SourceSnapshot s : sources) {
            // 商户租户 = 命令 tenantId；归属（owner）已在 availableSources 取数时解析
            if (mappingApi.findActive(command.tenantId(), command.mchNo(),
                    s.channelCode(), s.sourceNo()).isPresent()) {
                kept.add(s);
            } else {
                eliminatedOut.add(new RouteApi.Elimination(s.sourceNo(), "MAPPING",
                        "MAPPING_NOT_ACTIVE"));
            }
        }
        return kept;
    }

    /**
     * P1-24 ②（S02 路由第 1 步令牌淘汰）：ALIPAY 候选按商户台账令牌可用性淘汰——
     * {@code hasUsableToken=false}（令牌 REVOKED / 已过 re_expires_at）即淘汰，
     * 记 {@code eliminated("TOKEN","TOKEN_INVALID")}。WXPAY 等其它渠道无令牌概念，不受影响。
     * 台账契约未装配（单测/过渡期）时跳过本步并 warn（只告警一次，避免刷日志）；
     * 台账查询异常按 fail-open 保留候选（与灰度读失败同口径，不把路由整体打挂）。
     */
    private List<SourceSnapshot> filterByUsableToken(List<SourceSnapshot> sources,
                                                     RouteCommand command,
                                                     List<RouteApi.Elimination> eliminatedOut) {
        if (sources.isEmpty()) {
            return sources;
        }
        ChannelMerchantMappingApi mappingApi = mappingApiProvider == null
                ? null : mappingApiProvider.getIfAvailable();
        if (mappingApi == null) {
            if (tokenFilterWarned.compareAndSet(false, true)) {
                log.warn("channel merchant mapping api not assembled, "
                        + "skip route token-availability filter: mch={}", command.mchNo());
            }
            return sources;
        }
        List<SourceSnapshot> kept = new ArrayList<>();
        for (SourceSnapshot s : sources) {
            if (!"ALIPAY".equalsIgnoreCase(s.channelCode())) {
                kept.add(s);
                continue;
            }
            try {
                if (mappingApi.hasUsableToken(command.tenantId(), command.mchNo(),
                        s.channelCode(), s.sourceNo())) {
                    kept.add(s);
                } else {
                    eliminatedOut.add(new RouteApi.Elimination(
                            s.sourceNo(), "TOKEN", "TOKEN_INVALID"));
                }
            } catch (RuntimeException e) {
                log.warn("route token-availability query failed, keep candidate {}",
                        s.sourceNo(), e);
                kept.add(s);
            }
        }
        return kept;
    }

    /** S02：规则过滤结果——收敛后的候选集 + 本次被流量放行的规则（用于决策日志版本口径）。 */
    private record RuleFilter(List<SourceSnapshot> sources, List<RouteRulePO> activeRules) {
        /** 决策日志规则版本口径：按优先级排序后第一条被放行的规则的版本；无放行规则为 null。 */
        String primaryRuleVersion() {
            return activeRules == null || activeRules.isEmpty()
                    ? null : activeRules.get(0).version;
        }
    }

    /** S02：同 key（rule_no/source_no）多版本行——先剔除未到生效时刻的行，再保留最新生效行（id 最大者）。 */
    private <T> List<T> latestPerKey(List<T> rows, java.util.function.Function<T, String> keyFn,
                                     java.time.LocalDateTime now) {
        Map<String, T> latest = new HashMap<>();
        for (T row : rows) {
            if (!effectiveNow(effectiveFromOf(row), now)) {
                continue;
            }
            String key = keyFn.apply(row);
            T existing = latest.get(key);
            if (existing == null || rowIdOf(row) > rowIdOf(existing)) {
                latest.put(key, row);
            }
        }
        return new ArrayList<>(latest.values());
    }

    private long rowIdOf(Object row) {
        if (row instanceof RouteRulePO rule) {
            return rule.id == null ? 0L : rule.id;
        }
        if (row instanceof RouteWeightPO weight) {
            return weight.id == null ? 0L : weight.id;
        }
        return 0L;
    }

    private java.time.LocalDateTime effectiveFromOf(Object row) {
        if (row instanceof RouteRulePO rule) {
            return rule.effectiveFrom;
        }
        if (row instanceof RouteWeightPO weight) {
            return weight.effectiveFrom;
        }
        return null;
    }

    /** S02：行是否在当前时刻生效——effective_from 为空视为历史遗留数据，仍生效（向后兼容）。 */
    private static boolean effectiveNow(java.time.LocalDateTime effectiveFrom,
                                        java.time.LocalDateTime now) {
        return effectiveFrom == null || !effectiveFrom.isAfter(now);
    }

    /**
     * 规则只做目标集合收敛：生效规则里被本次灰度放行的，号源必须被任一规则目标命中；
     * 无规则或本次灰度全部未放行时不额外过滤（保持现状）。
     * target_json 约定 {"sources":[...],"channels":[...]}；格式错误宁可不命中，避免放行未授权号源。
     */
    private RuleFilter applyRules(List<SourceSnapshot> sources, RouteCommand command,
                                  String spNo, java.time.LocalDateTime now) {
        List<RouteRulePO> rules = new ArrayList<>(latestPerKey(ruleMapper.selectList(
                new Query<RouteRulePO>().eq("status", "EFFECTIVE")), r -> r.ruleNo, now));
        // S02：版本化后同 key 可能同时存在多行，查询不再依赖 priority 单层排序；
        // 每轮决策按 priority 重新排序，保证"第一条生效规则"口径稳定。
        rules.sort(java.util.Comparator.comparing(r -> r.priority == null
                ? Integer.MAX_VALUE : r.priority));
        if (rules.isEmpty()) return new RuleFilter(sources, List.of());

        Map<String, RouteGrayApi.GrayRule> gray = loadGrayRules();
        int bucket = bucket(command);
        List<RouteRulePO> activeRules = rules.stream()
                .filter(rule -> grayAllows(rule.ruleNo, spNo, bucket, gray))
                .toList();
        // 本次流量没有被任何规则放行（例如灰度回退/分桶未命中）→ 不做规则过滤
        if (activeRules.isEmpty()) return new RuleFilter(sources, activeRules);

        return new RuleFilter(sources.stream().filter(s -> activeRules.stream().anyMatch(rule -> {
            if (rule.sceneCode != null && !rule.sceneCode.isBlank() && !rule.sceneCode.equals(command.scene())) return false;
            if (rule.categoryCode != null && !rule.categoryCode.isBlank()
                    && !rule.categoryCode.equals(command.categoryCode())) return false;
            if (rule.amountMin != null && command.amountFen() < rule.amountMin) return false;
            if (rule.amountMax != null && command.amountFen() > rule.amountMax) return false;
            try {
                JsonNode target = objectMapper.readTree(rule.targetJson);
                boolean sourceHit = target.path("sources").toString().contains("\"" + s.sourceNo() + "\"");
                boolean channelHit = target.path("channels").toString().contains("\"" + s.channelCode() + "\"");
                return sourceHit || channelHit;
            } catch (Exception e) {
                return false;
            }
        })).toList(), activeRules);
    }

    /**
     * 读一次灰度快照。治理域未装配、查询异常都按"无灰度"处理：
     * 灰度是放量减速器，不能因为读不到配置就把路由整体打挂。
     */
    private Map<String, RouteGrayApi.GrayRule> loadGrayRules() {
        Map<String, RouteGrayApi.GrayRule> map = new HashMap<>();
        if (grayApiProvider == null) {
            return map;
        }
        try {
            RouteGrayApi api = grayApiProvider.getIfAvailable();
            if (api == null) {
                return map;
            }
            for (RouteGrayApi.GrayRule rule : api.activeReleases()) {
                map.putIfAbsent(grayKey(rule.ruleCode(), rule.spNo()), rule);
            }
        } catch (RuntimeException e) {
            log.warn("route gray query failed, fallback to no-gray", e);
        }
        return map;
    }

    /** 服务商级发布优先，spNo 为空的发布表示全平台。 */
    private static boolean grayAllows(String ruleCode, String spNo, int bucket,
                                      Map<String, RouteGrayApi.GrayRule> gray) {
        RouteGrayApi.GrayRule rule = gray.get(grayKey(ruleCode, spNo));
        if (rule == null) {
            rule = gray.get(grayKey(ruleCode, null));
        }
        if (rule == null) {
            return true;
        }
        if ("ROLLED_BACK".equals(rule.status())) {
            return false;
        }
        if (rule.stageBp() >= 10000) {
            return true;
        }
        return bucket < rule.stageBp();
    }

    private static String grayKey(String ruleCode, String spNo) {
        return (ruleCode == null ? "" : ruleCode) + "|" + (spNo == null ? "" : spNo);
    }

    /**
     * 确定性分桶：requestKey 缺失时用租户+商户+金额兜底，保证同一笔请求多次计算稳定。
     * 10000 基点与 §8.4 的 1%/10%/50%/100% 对齐。
     */
    private static int bucket(RouteCommand command) {
        String seed = command.requestKey();
        if (seed == null || seed.isBlank()) {
            seed = command.tenantId() + "|" + command.mchNo() + "|" + command.amountFen();
        }
        return Math.floorMod(seed.hashCode(), 10000);
    }
}
