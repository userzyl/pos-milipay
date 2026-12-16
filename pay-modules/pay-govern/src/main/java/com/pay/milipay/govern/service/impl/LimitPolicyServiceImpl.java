package com.pay.milipay.govern.service.impl;

import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.contracts.limit.LimitPolicyApi;
import com.pay.milipay.govern.repository.model.LimitPolicyPO;
import com.pay.milipay.govern.repository.LimitPolicyRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 监管/渠道限额只读实现（16 §3 / P1-12 #11）。
 * 取该 scope 下已生效的最新 ACTIVE 记录；未配置返回 empty，由交易层按其余层取严。
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class LimitPolicyServiceImpl implements LimitPolicyService, LimitPolicyApi {

    private final LimitPolicyRepository mapper;

    public LimitPolicyServiceImpl(LimitPolicyRepository mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<Limits> regulatorLimits() {
        return find("REGULATOR", "GLOBAL");
    }

    @Override
    public Optional<Limits> channelLimits(String channelCode) {
        if (channelCode == null || channelCode.isBlank()) {
            return Optional.empty();
        }
        return find("CHANNEL", channelCode);
    }

    private Optional<Limits> find(String scopeType, String scopeRef) {
        LimitPolicyPO po = mapper.selectOne(new Query<LimitPolicyPO>()
                .eq("scope_type", scopeType).eq("scope_ref", scopeRef)
                .eq("status", "ACTIVE").le("effective_from", LocalDateTime.now())
                .orderByDesc("effective_from").orderByDesc("id").last("LIMIT 1"));
        if (po == null) {
            return Optional.empty();
        }
        return Optional.of(new Limits(po.singleLimit, po.dailyLimit, po.monthlyLimit));
    }
}
