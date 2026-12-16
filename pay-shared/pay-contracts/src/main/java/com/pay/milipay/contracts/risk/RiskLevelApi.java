package com.pay.milipay.contracts.risk;

import java.util.Optional;

/**
 * 风险等级联动契约（主文档 §12.3 第 2968–2984 行）。
 *
 * <p>文档口径是"高风险四项必须同时存在，缺一项即不合规"：
 * <ol>
 *   <li>T+7 结算</li>
 *   <li>单笔 + 日累计双限</li>
 *   <li>禁止新增分账接收方（<b>存量关系不变</b>，分账本身仍正常）</li>
 *   <li>双人复核</li>
 * </ol>
 * 另有一条不可破的底线：<b>风控不阻塞履约</b>——无论等级如何，退款、查询、对账都必须可用。</p>
 *
 * <p>契约不返回枚举而是返回四项布尔/数值，避免下游模块为读一个等级而依赖 pay-risk 内部枚举
 * （跨模块耦合会在 pay-risk 换实现时全部编译失败）。</p>
 */
public interface RiskLevelApi {

    String CONTRACT_VERSION = "v1";

    /**
     * 等级联动快照。
     *
     * @param grade             LOW / MID / HIGH（未知按 HIGH 处理，最严）
     * @param settlementDays    结算账期自然日：LOW/MID=1（T+1）、HIGH=7（T+7）
     * @param singleLimitFen    单笔限额（分）；null 表示不限
     * @param dailyLimitFen     日累计限额（分）；null 表示不限
     * @param allowNewReceiver  是否允许<b>新增</b>分账接收方
     * @param dualReview        处置是否必须双人复核
     */
    record Linkage(String grade, int settlementDays, Long singleLimitFen, Long dailyLimitFen,
                   boolean allowNewReceiver, boolean dualReview) {

        /** 资金履约动作（退款/查询/对账/结算查询）永远可用，不受等级影响（§12.3 末段）。 */
        public boolean fulfillmentAllowed() {
            return true;
        }

        public boolean high() {
            return "HIGH".equalsIgnoreCase(grade);
        }
    }

    /**
     * 取商户的风险联动快照。
     *
     * <p>无等级记录时返回 LOW（进件初评前的默认），而不是空——调用方不该为"没评过级"
     * 写一条分支。</p>
     *
     * @param tenantId 租户
     * @param mchNo    商户号
     */
    Linkage linkageOf(String tenantId, String mchNo);

    /** 分级查询，便于调用方在无商户上下文时按租户取。 */
    default Optional<Linkage> tryLinkageOf(String tenantId, String mchNo) {
        if (tenantId == null || tenantId.isBlank() || mchNo == null || mchNo.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(linkageOf(tenantId, mchNo));
    }
}
