package com.pay.milipay.contracts.route;

import java.util.List;

/**
 * 路由决策契约。只返回决策 VO，不写交易表、不写 route_decision_log；
 * 决策日志由 pay-trade 在支付单事务内落库。
 */
public interface RouteApi {

    /**
     * v4（S02）：RouteDecision 扩展 ruleVersion/weightVersion/costBp 三个可解释要素，
     * 供 pay-trade 落决策日志（route_decision_log.cost_snapshot/rule_version/weight_version）。
     * 兼容 8 参/9 参历史构造，调用方无需同批改。
     */
    String CONTRACT_VERSION = "v4";

    record RouteCommand(String tenantId, String mchNo, String channelCode, String scene,
                        String categoryCode, long amountFen, String requestKey) {
    }

    record Candidate(String sourceNo, String channelCode, long costFen, int weight) {
    }

    record Elimination(String sourceNo, String step, String reason) {
    }

    /**
     * 路由决策。
     *
     * @param selectedSourceOwnerTenantId 选中号源的归属租户（服务商）。凭证按此租户登记，
     *                                    下单装配时必须用它；为空表示路由未回填，调用方必须拒绝。
     * @param ruleVersion 本次参与决策的规则版本（按优先级取第一条生效规则的 version；无规则命中为 null）。
     * @param weightVersion 选中号源当前生效的权重版本（route_weight.version；未配置权重为 null）。
     * @param costBp 选中号源的成本快照（基点 bp，取 ChannelQueryApi.currentCost.costBp；未配置为 null）。
     */
    record RouteDecision(boolean ok, String selectedSource, String selectedChannelCode,
                         String noRouteReason, List<Candidate> candidates,
                         List<Elimination> eliminated, long totalWeight, long elapsedMs,
                         String selectedSourceOwnerTenantId,
                         String ruleVersion, String weightVersion, Integer costBp) {

        /** 兼容 v3 的 9 参构造：归属租户已知，可解释三要素未回填（历史调用方/测试）。 */
        public RouteDecision(boolean ok, String selectedSource, String selectedChannelCode,
                             String noRouteReason, List<Candidate> candidates,
                             List<Elimination> eliminated, long totalWeight, long elapsedMs,
                             String selectedSourceOwnerTenantId) {
            this(ok, selectedSource, selectedChannelCode, noRouteReason, candidates, eliminated,
                    totalWeight, elapsedMs, selectedSourceOwnerTenantId, null, null, null);
        }

        /** 兼容 v2 的 8 参构造：归属租户未知（历史调用方/测试），新链路必须显式回填。 */
        public RouteDecision(boolean ok, String selectedSource, String selectedChannelCode,
                             String noRouteReason, List<Candidate> candidates,
                             List<Elimination> eliminated, long totalWeight, long elapsedMs) {
            this(ok, selectedSource, selectedChannelCode, noRouteReason, candidates, eliminated,
                    totalWeight, elapsedMs, null);
        }
    }

    RouteDecision decide(RouteCommand command);
}
