package com.pay.milipay.govern.service;

import com.pay.milipay.govern.repository.model.SaasEntitlementPO;

public interface EntitlementService {

    public SaasEntitlementPO require(String tenantId, String capabilityCode);
    public SaasEntitlementPO consume(String tenantId, String capabilityCode, long amount);
}
