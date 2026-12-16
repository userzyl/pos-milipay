package com.pay.milipay.contracts.route;

import java.util.List;

/**
 * P-D1：号源分配只读契约（供存量凭证 → 商户渠道映射台账迁移使用）。
 *
 * <p>只返回 ACTIVE 分配，不修改分配数据；实现方在 pay-route。</p>
 */
public interface SourceAllocationQueryApi {

    String CONTRACT_VERSION = "v1";

    record Allocation(String tenantId, String sourceNo, String mchNo, String scene) {
    }

    List<Allocation> activeBySource(String sourceNo);
}
