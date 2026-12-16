package com.pay.milipay.route.service;

import com.pay.milipay.contracts.route.RouteApi;

public interface RouteEngineService extends RouteApi {

    public RouteDecision decide(RouteCommand command);
}
