package com.pay.milipay.risk.service;

import com.pay.milipay.contracts.risk.RiskApi;

public interface RiskEvaluationService extends RiskApi {

    public RiskDecision evaluate(RiskRequest request);
    public boolean underLegalHold(String tenantId, String scopeType, String scopeRef);
    public boolean underLegalHold(RiskApi.HoldScope scope);
}
