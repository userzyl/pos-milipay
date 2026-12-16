package com.pay.milipay.contracts.trade;

import java.util.Optional;

/**
 * 交易只读/状态修正契约。退款、结算、通知只通过本契约读取交易状态并回写退款结果。
 */
public interface TradeQueryApi {
    String CONTRACT_VERSION = "v1";

    /** 支付单快照。金额单位分。sourceNo 为下单时选中的号源（M08：退款/查单按它装配凭证）。 */
    record PaySnapshot(String payNo, String tenantId, String mchNo, String channelCode,
                       long amount, long paidAmount, String status, String sourceNo) {

        /** 兼容既有构造：未知号源（历史/单测），调用方按全局适配器回落。 */
        public PaySnapshot(String payNo, String tenantId, String mchNo, String channelCode,
                           long amount, long paidAmount, String status) {
            this(payNo, tenantId, mchNo, channelCode, amount, paidAmount, status, null);
        }
    }

    Optional<PaySnapshot> find(String tenantId, String payNo);

    /** M05：退款优先按渠道单号（微信 transaction_id / 支付宝 trade_no）；未知返回 null。 */
    default String channelOrderNoOf(String tenantId, String payNo) {
        return null;
    }

    /**
     * 统计某租户/商户下仍在途的支付单笔数（§4.10.1 渠道下线前置、§5.5.2 在途清单）。
     *
     * <p>在途 = {@code PAYING}（等待渠道结果）与 {@code UNKNOWN}（未知态待收敛）。
     * 已终态（SUCCESS/FAILED/CLOSED）不计入。</p>
     *
     * @param tenantId 租户
     * @param mchNo    商户；为空表示该租户全部商户
     * @return 在途笔数
     */
    default long countInFlight(String tenantId, String mchNo) {
        return 0L;
    }

    /**
     * 统计某号源下仍在途的支付单笔数（S01 号源停用/渠道下线前置）。
     *
     * <p>在途口径与 {@link #countInFlight} 一致：{@code PAYING}（等待渠道结果）与
     * {@code UNKNOWN}（未知态待收敛），只是把租户/商户维度换成号源维度。
     * {@code pay_order.source_id} 全局唯一（下单时选中的号源），因此按号源统计
     * 天然覆盖其下所有商户租户的订单；{@code ownerTenantId}（号源归属租户）
     * 仅作为调用方身份语义，不参与 SQL 谓词。</p>
     *
     * @param ownerTenantId 号源归属租户（来源语义，不参与过滤）
     * @param sourceNo      号源编号
     * @return 在途笔数
     */
    default long countInFlightBySource(String ownerTenantId, String sourceNo) {
        return 0L;
    }

    /**
     * 按平台单号反查归属（仅对账文件回填租户/商户使用）。pay_no 全局唯一；
     * 实现方只返回归属字段，不做跨租户数据裁剪。
     */
    default Optional<PaySnapshot> findByPayNo(String payNo) {
        return Optional.empty();
    }

    /**
     * S08：对账用平台侧交易行（按业务日期 + 渠道导出；供对账跑批 T-13 比对）。
     *
     * <p>只导出已收敛的支付成功单（status=SUCCESS）；金额单位分；outTradeNo 用于
     * 重付场景按业务单归并。默认空列表 = 未实现，调用方不得把空当"无交易"。</p>
     */
    record ReconLine(String tenantId, String mchNo, String payNo, String outTradeNo,
                     String channelTradeNo, long amount, long fee, String status) {
    }

    default java.util.List<ReconLine> reconLines(java.time.LocalDate settleDate,
                                                 String channelCode) {
        return java.util.List.of();
    }

    /**
     * 退款成功后修正支付单状态（部分/全额），由 trade 状态机执行并写轨迹。
     *
     * @param full 是否已全额退完
     */
    void markRefunded(String tenantId, String payNo, boolean full);
}
