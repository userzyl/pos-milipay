package com.pay.milipay.contracts.settle;

import java.util.List;

/**
 * 分账回退契约（FIN-06）：退款前必须先把该笔支付的有效分账回退，再退本金。
 */
public interface SplitReverseApi {

    String CONTRACT_VERSION = "v1";

    record SplitRef(String splitNo, String payNo, String status, long amountFen) {
    }

    /** 查询该支付单仍有效（PROCESSING/SUCCESS）的分账单。 */
    List<SplitRef> activeByPayNo(String tenantId, String payNo);

    /** 退款前回退该支付单全部分账；返回回退条数。任一失败抛异常，阻断退款。 */
    int reverseForRefund(String tenantId, String payNo, String refundNo);

    /**
     * F02：对 {@code reverse_pending=1} 的分账单重新发起回退结果查询。
     * S11/W17 已接入：实现方按号源装配适配器调用 {@code splitReverseQuery}，
     * 仅渠道返回 SUCCESS 才置 REVERSED 并清 reverse_pending；未知态保持 pending 转人工
     * （裁决 2：不新增状态值）。
     */
    default int pollReversePending(String tenantId) {
        return 0;
    }
}
