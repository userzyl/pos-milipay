package com.pay.milipay.contracts.risk;

import java.util.List;

/**
 * 制裁/PEP/名单筛查（CHN-07）。KYC 提交前必须调用；返回 FAILED 时不得放行。
 * 名单值只以哈希比对，返回的命中只带脱敏摘要。
 */
public interface SanctionsScreeningApi {

    enum Status { CLEAR, HIT, FAILED }

    record Query(String name, String idNo, String objectType) {
    }

    record Hit(String listType, String objectMask, String reason) {
    }

    record Result(Status status, List<Hit> hits, String ref) {
    }

    Result screen(Query query);
}
