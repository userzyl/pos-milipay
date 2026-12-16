package com.pay.milipay.contracts.trade;

import java.time.LocalDateTime;
import java.util.Collection;

/**
 * 服务商首页只读聚合（P-SP-01）。
 *
 * <p>只返回汇总值，不暴露订单明细；调用方必须显式传入本服务商名下的商户号。</p>
 */
public interface PartnerSummaryApi {

    String CONTRACT_VERSION = "v1";

    record TradeSummary(long successAmountFen, long successCount, long abnormalPending) {
    }

    TradeSummary summarize(String tenantId, Collection<String> mchNos,
                           LocalDateTime fromInclusive, LocalDateTime toExclusive);
}
