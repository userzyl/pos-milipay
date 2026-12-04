package com.pay.milipay.route.service;

import com.pay.milipay.contracts.channel.ChannelQueryApi.SourceSnapshot;
import com.pay.milipay.contracts.route.RouteApi.Candidate;
import com.pay.milipay.contracts.route.RouteApi.Elimination;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 路由五步选择（02/16 §1）：状态 → 额度 → 场景 → 权重 → 成本校验。
 * 顺序写死，不可配置；成本只做校验，不拿成本当选择器。
 */
public final class RouteSelector {

    public record Selection(boolean ok, String selectedSource, String noRouteReason,
                            List<Candidate> candidates, List<Elimination> eliminated,
                            long totalWeight) {
    }

    private RouteSelector() {
    }

    public static Selection select(long amountFen, String scene, String requestKey,
                                   List<SourceSnapshot> sources, Map<String, Integer> weights,
                                   Set<String> degradedSources, Set<String> degradedChannels,
                                   boolean degradedGlobal, int healthThreshold) {
        List<Elimination> eliminated = new ArrayList<>();
        List<SourceSnapshot> stage = new ArrayList<>();

        // ① 状态闸：停用/维护/降级/健康不达标
        for (SourceSnapshot s : sources) {
            if (degradedGlobal || degradedSources.contains(s.sourceNo())
                    || degradedChannels.contains(s.channelCode())) {
                eliminated.add(new Elimination(s.sourceNo(), "STATUS", "DEGRADED"));
            } else if (!"EFFECTIVE".equals(s.status()) && !"WARNING".equals(s.status())) {
                eliminated.add(new Elimination(s.sourceNo(), "STATUS", "NOT_EFFECTIVE"));
            } else if (s.healthScore() < healthThreshold) {
                eliminated.add(new Elimination(s.sourceNo(), "STATUS", "HEALTH_LOW"));
            } else {
                stage.add(s);
            }
        }

        // ② 额度闸：剩余额度必须覆盖本笔
        List<SourceSnapshot> afterLimit = new ArrayList<>();
        for (SourceSnapshot s : stage) {
            if (s.remainQuotaFen() < amountFen) {
                eliminated.add(new Elimination(s.sourceNo(), "LIMIT", "QUOTA_EXHAUSTED"));
            } else {
                afterLimit.add(s);
            }
        }

        // ③ 场景闸
        List<SourceSnapshot> afterScene = new ArrayList<>();
        for (SourceSnapshot s : afterLimit) {
            if (scene != null && !scene.isBlank() && !s.scenes().contains(scene)) {
                eliminated.add(new Elimination(s.sourceNo(), "SCENE", "SCENE_NOT_OPEN"));
            } else {
                afterScene.add(s);
            }
        }

        // ⑤ 权重：0 不参与；按 requestKey 哈希做加权随机（禁止轮询）
        List<SourceSnapshot> weighted = new ArrayList<>();
        long totalWeight = 0;
        for (SourceSnapshot s : afterScene) {
            int weight = weights.getOrDefault(s.sourceNo(), 0);
            if (weight <= 0) {
                eliminated.add(new Elimination(s.sourceNo(), "WEIGHT", "WEIGHT_ZERO"));
            } else {
                weighted.add(s);
                totalWeight += weight;
            }
        }
        if (weighted.isEmpty() || totalWeight == 0) {
            return new Selection(false, null, reason(eliminated), List.of(), eliminated, totalWeight);
        }
        long target = Math.floorMod(requestKey == null ? 0 : requestKey.hashCode(), totalWeight);
        SourceSnapshot selected = null;
        long cursor = 0;
        List<Candidate> candidates = new ArrayList<>();
        for (SourceSnapshot s : weighted) {
            int weight = weights.getOrDefault(s.sourceNo(), 0);
            cursor += weight;
            candidates.add(new Candidate(s.sourceNo(), s.channelCode(), s.costFen(), weight));
            if (selected == null && target < cursor) {
                selected = s;
            }
        }
        // ⑥ 成本校验：成本快照必须非负（0 视为未配置，仍需真实成本版本才能生产路由）
        if (selected.costFen() < 0) {
            eliminated.add(new Elimination(selected.sourceNo(), "COST", "COST_INVALID"));
            return new Selection(false, null, "COST_INVALID", candidates, eliminated, totalWeight);
        }
        return new Selection(true, selected.sourceNo(), null, candidates, eliminated, totalWeight);
    }

    private static String reason(List<Elimination> eliminated) {
        if (eliminated.isEmpty()) return "NO_CANDIDATE";
        long status = eliminated.stream().filter(e -> "STATUS".equals(e.step())).count();
        long limit = eliminated.stream().filter(e -> "LIMIT".equals(e.step())).count();
        long scene = eliminated.stream().filter(e -> "SCENE".equals(e.step())).count();
        long weight = eliminated.stream().filter(e -> "WEIGHT".equals(e.step())).count();
        if (status > 0 && limit == 0 && scene == 0 && weight == 0) return "ALL_CHANNEL_UNAVAILABLE";
        if (limit > 0 && status == 0 && scene == 0 && weight == 0) return "ALL_QUOTA_EXHAUSTED";
        if (scene > 0 && status == 0 && limit == 0 && weight == 0) return "ALL_SCENE_NOT_OPEN";
        if (weight > 0 && status == 0 && limit == 0 && scene == 0) return "ALL_WEIGHT_ZERO";
        return "NO_ROUTE";
    }
}
