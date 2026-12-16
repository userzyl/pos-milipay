package com.pay.milipay.contracts.settle;

/**
 * 退款预冻结契约（02/17T §1 账户模型、01/07-5 TX-11）。
 *
 * <p>三段式：freeze（available→frozen）→ settle（frozen 消耗）或 release（frozen→available）。
 * 未知态保持 frozen，由调用方查单收敛，禁止盲释放。实现方必须保证三列变更与流水同事务。</p>
 */
public interface AccountFreezeApi {

    String CONTRACT_VERSION = "v1";

    /** 冻结；账户不存在或可用余额不足时抛领域异常。返回冻结流水号。 */
    String freeze(String tenantId, String mchNo, long amountFen, String refNo);

    /** 释放冻结（失败/取消）：frozen → available。 */
    String release(String tenantId, String mchNo, long amountFen, String refNo);

    /** 冻结转已退（成功）：frozen 消耗，不改 available。 */
    String settle(String tenantId, String mchNo, long amountFen, String refNo);

    /**
     * 划付提交：available → in_transit（17T §8 / F-11）。
     * 划付到账后由回执调用方另行落账；失败回执再把 in_transit 退回 available。
     */
    String inTransit(String tenantId, String mchNo, long amountFen, String refNo);

    /**
     * 结算生成即冻结后的划付提交：frozen → in_transit（不再从 available 重复扣减）。
     */
    String payoutFromFrozen(String tenantId, String mchNo, long amountFen, String refNo);

    /** 划付到账：in_transit 消耗（资金离开账户），balance 同步减少。 */
    String settleInTransit(String tenantId, String mchNo, long amountFen, String refNo);

    /** 划付失败：in_transit 退回 available，balance 不变。 */
    String releaseInTransit(String tenantId, String mchNo, long amountFen, String refNo);

    /**
     * 划付失败但需要重试：in_transit 退回 frozen（而不是 available），保证下一次 payoutFromFrozen 可用。
     */
    String refreezeInTransit(String tenantId, String mchNo, long amountFen, String refNo);

    /** 提现提交（V105 / §10.4）：available → in_transit（只能提可提现余额，不可提冻结与在途）。 */
    String withdrawInTransit(String tenantId, String mchNo, long amountFen, String refNo);

    /** 提现到账：in_transit 消耗（资金离开账户），balance 同步减少。 */
    String withdrawPaid(String tenantId, String mchNo, long amountFen, String refNo);

    /** 提现失败/退票：in_transit 退回 available（可提现余额恢复），balance 不变。 */
    String withdrawFailedRelease(String tenantId, String mchNo, long amountFen, String refNo);

    /**
     * 支付是否已入账（存在 PAY_IN 凭证）。
     *
     * <p>退款执行前的前置校验：未入账就退款会造成"付出去了、收入没记"的账实不符。
     * 返回 {@code Optional.empty()} 表示实现方不提供判定，调用方按放行处理（兼容未升级的实现/测试替身）；
     * 正常实现必须给出明确布尔值。</p>
     */
    default java.util.Optional<Boolean> paymentPosted(String tenantId, String payNo) {
        return java.util.Optional.empty();
    }
}
