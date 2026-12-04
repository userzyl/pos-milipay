package com.pay.milipay.contracts.route;

import java.util.List;

/**
 * 路由决策契约。只返回决策 VO，不写交易表、不写 route_decision_log；
 * 决策日志由 pay-trade 在支付单事务内落库。
 */
public interface RouteApi {

    String CONTRACT_VERSION = "v2";

    record RouteCommand(String tenantId, String mchNo, String channelCode, String scene,
                        String categoryCode, long amountFen, String requestKey) {
    }

    record Candidate(String sourceNo, String channelCode, long costFen, int weight) {
    }

    record Elimination(String sourceNo, String step, String reason) {
    }

    record RouteDecision(boolean ok, String selectedSource, String noRouteReason,
                         List<Candidate> candidates, List<Elimination> eliminated,
                         long totalWeight, long elapsedMs) {
    }

    RouteDecision decide(RouteCommand command);
}
