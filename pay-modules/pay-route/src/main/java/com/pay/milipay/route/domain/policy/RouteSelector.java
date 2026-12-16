package com.pay.milipay.route.domain.policy;

import com.pay.milipay.contracts.channel.ChannelQueryApi.SourceSnapshot;
import com.pay.milipay.contracts.route.RouteApi.Candidate;
import com.pay.milipay.contracts.route.RouteApi.Elimination;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 路由五步选择（02/16 §1、01/07-4 R8.2-1）：状态 → 额度 → 场景 → 权重 → 成本次序。
 *
 * <p>顺序写死不可调（主文档 §8.1 第 2286–2291 行给了四条理由）。第 4、5 步都是
 * <b>只排序不淘汰</b>；成本是第 5 步，第 2284 行原文「成本（<b>仅同权重内作次序</b>）」——
 * 成本不跨权重比较，否则会出现第 2291 行明令禁止的"为省几分钱，选了个低权重的号源"。</p>
 *
 * <p>健康不达标只在权重步降 0，不在可用性闸淘汰（R8.2-12）。</p>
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
                                   boolean degradedGlobal) {
        return select(amountFen, scene, requestKey, sources, weights, degradedSources,
                degradedChannels, degradedGlobal,
                java.util.concurrent.ThreadLocalRandom.current());
    }

    /** 加权随机；测试可注入固定种子 Random 复现。 */
    public static Selection select(long amountFen, String scene, String requestKey,
                                   List<SourceSnapshot> sources, Map<String, Integer> weights,
                                   Set<String> degradedSources, Set<String> degradedChannels,
                                   boolean degradedGlobal, java.util.Random random) {
        List<Elimination> eliminated = new ArrayList<>();
        List<SourceSnapshot> stage = new ArrayList<>();

        // 第 0 步：渠道能力矩阵。矩阵不支持的场景直接淘汰，不进入状态/额度计算。
        for (SourceSnapshot s : sources) {
            if (scene != null && !scene.isBlank()
                    && (s.capabilities() == null || !s.capabilities().contains(scene))) {
                eliminated.add(new Elimination(s.sourceNo(), "CAPABILITY", "CAPABILITY_NOT_OPEN"));
            } else {
                stage.add(s);
            }
        }

        // ① 状态闸：停用/维护/降级。健康不在可用性闸淘汰（07-4 R8.2-12）
        List<SourceSnapshot> statusStage = new ArrayList<>();
        for (SourceSnapshot s : stage) {
            if (degradedGlobal || degradedSources.contains(s.sourceNo())
                    || degradedChannels.contains(s.channelCode())) {
                eliminated.add(new Elimination(s.sourceNo(), "STATUS", "DEGRADED"));
            } else if (!"EFFECTIVE".equals(s.status()) && !"WARNING".equals(s.status())) {
                eliminated.add(new Elimination(s.sourceNo(), "STATUS", "NOT_EFFECTIVE"));
            } else {
                statusStage.add(s);
            }
        }

        // ② 额度闸：剩余额度必须覆盖本笔
        List<SourceSnapshot> afterLimit = new ArrayList<>();
        for (SourceSnapshot s : statusStage) {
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

        // ⑤ 权重：加权随机（ThreadLocalRandom，测试注入固定种子）；权重 0 不参与。
        // M01：健康分只展示、不参与淘汰/降权；需要摘除时走 degrade_switch（人工/自动）。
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
        long target = (long) (random.nextDouble() * totalWeight);
        if (target >= totalWeight) {
            target = totalWeight - 1;
        }
        // 扇区累计：先确定 target 落在哪个号源的扇区。语义与改造前完全一致，
        // 唯一变化是"命中扇区后不直接采用该号源，而是进它所属的权重档内再择优"。
        SourceSnapshot sectorHit = null;
        long cursor = 0;
        List<Candidate> candidates = new ArrayList<>();
        for (SourceSnapshot s : weighted) {
            int weight = weights.getOrDefault(s.sourceNo(), 0);
            cursor += weight;
            candidates.add(new Candidate(s.sourceNo(), s.channelCode(), s.costFen(), weight));
            if (sectorHit == null && target < cursor) {
                sectorHit = s;
            }
        }
        if (sectorHit == null) {
            // 理论上到不了这里（target < totalWeight），兜底取最后一个避免 NPE
            sectorHit = weighted.get(weighted.size() - 1);
        }

        // 第 5 步 成本（§8.1 第 2284 行「仅同权重内作次序」）：
        // 只在 sectorHit 所属的【同权重档】内比成本，绝不跨档比较——
        // 跨档比较会让"低成本低权重"盖过"高权重"，等于用成本改写了权重语义。
        int hitWeight = weights.getOrDefault(sectorHit.sourceNo(), 0);
        SourceSnapshot selected = selectCheapestInTier(weighted, weights, hitWeight, random);

        // ⑥ 成本校验：成本快照必须非负（0 视为未配置，仍需真实成本版本才能生产路由）。
        // 注意：负成本【不淘汰档位】——它是"未配置"的数据问题，不是"成本高"。
        // 若让负成本回退到低权重档，等于让成本参与了淘汰，违反第 2284 行"不淘汰，只排序"。
        if (selected.costFen() < 0) {
            eliminated.add(new Elimination(selected.sourceNo(), "COST", "COST_INVALID"));
            return new Selection(false, null, "COST_INVALID", candidates, eliminated, totalWeight);
        }
        return new Selection(true, selected.sourceNo(), null, candidates, eliminated, totalWeight);
    }

    /**
     * 同权重档内取成本最低者；成本并列时在该档内随机（避免固定偏向某一个号源）。
     *
     * @param hitWeight 命中档的权重值（档的标志就是权重值本身）
     */
    private static SourceSnapshot selectCheapestInTier(List<SourceSnapshot> weighted,
                                                       Map<String, Integer> weights,
                                                       int hitWeight, java.util.Random random) {
        List<SourceSnapshot> tier = new ArrayList<>();
        for (SourceSnapshot s : weighted) {
            if (weights.getOrDefault(s.sourceNo(), 0) == hitWeight) {
                tier.add(s);
            }
        }
        if (tier.isEmpty()) {
            return weighted.get(weighted.size() - 1);
        }
        long minCost = Long.MAX_VALUE;
        for (SourceSnapshot s : tier) {
            // 负成本不参与"最低"竞争，避免 -1 被当成最便宜而被选中后立刻 COST_INVALID
            if (s.costFen() >= 0 && s.costFen() < minCost) {
                minCost = s.costFen();
            }
        }
        if (minCost == Long.MAX_VALUE) {
            // 整档成本都无效：直接返回档内首个，交由调用处的 COST_INVALID 分支处理
            return tier.get(0);
        }
        List<SourceSnapshot> cheapest = new ArrayList<>();
        for (SourceSnapshot s : tier) {
            if (s.costFen() == minCost) {
                cheapest.add(s);
            }
        }
        if (cheapest.size() == 1) {
            return cheapest.get(0);
        }
        return cheapest.get(random.nextInt(cheapest.size()));
    }

    /** 多因并存时返回主因（按闸门顺序 status → limit → scene → weight → mapping/token），不再退化为 NO_ROUTE。 */
    private static String reason(List<Elimination> eliminated) {
        if (eliminated.isEmpty()) return "NO_CANDIDATE";
        long status = eliminated.stream().filter(e -> "STATUS".equals(e.step())).count();
        long limit = eliminated.stream().filter(e -> "LIMIT".equals(e.step())).count();
        long scene = eliminated.stream().filter(e -> "SCENE".equals(e.step())).count();
        long weight = eliminated.stream().filter(e -> "WEIGHT".equals(e.step())).count();
        long mapping = eliminated.stream().filter(e -> "MAPPING".equals(e.step())).count();
        long token = eliminated.stream().filter(e -> "TOKEN".equals(e.step())).count();
        if (status > 0) return "ALL_CHANNEL_UNAVAILABLE";
        if (limit > 0) return "ALL_QUOTA_EXHAUSTED";
        if (scene > 0) return "ALL_SCENE_NOT_OPEN";
        if (weight > 0) return "ALL_WEIGHT_ZERO";
        // S02 ④：仅台账/令牌淘汰时给出"商户无绑定/令牌失效"，保持可解释。
        if (mapping > 0 && token == 0) return "MCH_NOT_BOUND";
        if (token > 0 && mapping == 0) return "TOKEN_INVALID";
        if (mapping > 0) return "MCH_NOT_BOUND";
        return "NO_ROUTE";
    }
}
