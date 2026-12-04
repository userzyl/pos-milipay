package com.pay.milipay.contracts.route;

/**
 * 路由决策契约。只返回决策 VO，不写交易表、不写 route_decision_log。
 */
public interface RouteApi {
    String CONTRACT_VERSION = "v1";
}
