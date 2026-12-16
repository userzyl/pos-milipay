package com.pay.milipay.govern.service;

import com.pay.milipay.contracts.limit.LimitPolicyApi;
import java.util.Optional;

public interface LimitPolicyService extends LimitPolicyApi {

    public Optional<Limits> regulatorLimits();
    public Optional<Limits> channelLimits(String channelCode);
}
