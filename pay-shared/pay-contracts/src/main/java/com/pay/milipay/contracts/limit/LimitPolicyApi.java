package com.pay.milipay.contracts.limit;

import java.util.Optional;

/**
 * 监管/渠道限额只读契约（16 §3 三层取严）。
 *
 * <p>号源容量与商户限额分别由渠道/商户域提供；交易层把监管、渠道、号源、商户四层
 * 取 min。本契约只返回监管与渠道两层，缺失表示该层未配置。</p>
 */
public interface LimitPolicyApi {

    String CONTRACT_VERSION = "v1";

    record Limits(Long singleLimit, Long dailyLimit, Long monthlyLimit) {
    }

    /** 全局监管限额（scope_type=REGULATOR，scope_ref=GLOBAL）。 */
    Optional<Limits> regulatorLimits();

    /** 渠道限额（scope_type=CHANNEL，scope_ref=channelCode）。 */
    Optional<Limits> channelLimits(String channelCode);
}
