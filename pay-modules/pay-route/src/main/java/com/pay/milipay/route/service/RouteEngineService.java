package com.pay.milipay.route.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.contracts.channel.ChannelQueryApi.SourceSnapshot;
import com.pay.milipay.contracts.route.RouteApi;
import com.pay.milipay.route.entity.DegradeSwitchPO;
import com.pay.milipay.route.entity.RouteRulePO;
import com.pay.milipay.route.entity.RouteWeightPO;
import com.pay.milipay.route.mapper.DegradeSwitchMapper;
import com.pay.milipay.route.mapper.RouteRuleMapper;
import com.pay.milipay.route.mapper.RouteWeightMapper;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 路由引擎：从 ChannelQueryApi 取号源快照，叠加权重/降级/规则后调用 RouteSelector。
 * 不写交易表；决策日志由 trade 同事务写入。
 */
@Service
@ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
public class RouteEngineService implements RouteApi {

    private final ChannelQueryApi channelQueryApi;
    private final RouteWeightMapper weightMapper;
    private final DegradeSwitchMapper degradeMapper;
    private final RouteRuleMapper ruleMapper;
    private final ObjectMapper objectMapper;

    public RouteEngineService(ChannelQueryApi channelQueryApi, RouteWeightMapper weightMapper,
                              DegradeSwitchMapper degradeMapper, RouteRuleMapper ruleMapper,
                              ObjectMapper objectMapper) {
        this.channelQueryApi = channelQueryApi;
        this.weightMapper = weightMapper;
        this.degradeMapper = degradeMapper;
        this.ruleMapper = ruleMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public RouteDecision decide(RouteCommand command) {
        long start = System.nanoTime();
        List<SourceSnapshot> sources = channelQueryApi.availableSources(
                command.tenantId(), command.channelCode(), command.scene());
        sources = applyRules(sources, command);

        Map<String, Integer> weights = new HashMap<>();
        weightMapper.selectList(new QueryWrapper<RouteWeightPO>().eq("status", "EFFECTIVE"))
                .forEach(w -> weights.put(w.sourceNo, w.weight));

        Set<String> degradedSources = new HashSet<>();
        Set<String> degradedChannels = new HashSet<>();
        boolean global = false;
        for (DegradeSwitchPO d : degradeMapper.selectList(
                new QueryWrapper<DegradeSwitchPO>().isNull("recovered_at"))) {
            switch (d.scopeType) {
                case "GLOBAL" -> global = true;
                case "CHANNEL" -> degradedChannels.add(d.scopeValue);
                case "SOURCE" -> degradedSources.add(d.scopeValue);
                default -> { }
            }
        }

        RouteSelector.Selection selection = RouteSelector.select(command.amountFen(), command.scene(),
                command.requestKey(), sources, weights, degradedSources, degradedChannels, global, 60);
        return new RouteDecision(selection.ok(), selection.selectedSource(), selection.noRouteReason(),
                selection.candidates(), selection.eliminated(), selection.totalWeight(),
                (System.nanoTime() - start) / 1_000_000L);
    }

    /**
     * 规则只做目标集合收敛：有生效规则时，号源必须被任一规则目标命中；无规则时不额外过滤。
     * target_json 约定 {"sources":[...],"channels":[...]}；格式错误宁可不命中，避免放行未授权号源。
     */
    private List<SourceSnapshot> applyRules(List<SourceSnapshot> sources, RouteCommand command) {
        List<RouteRulePO> rules = ruleMapper.selectList(new QueryWrapper<RouteRulePO>()
                .eq("status", "EFFECTIVE").orderByAsc("priority"));
        if (rules.isEmpty()) return sources;
        return sources.stream().filter(s -> rules.stream().anyMatch(rule -> {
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
        })).toList();
    }
}
