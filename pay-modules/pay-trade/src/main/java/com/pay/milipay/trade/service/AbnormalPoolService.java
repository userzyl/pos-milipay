package com.pay.milipay.trade.service;

import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.trade.repository.model.AbnormalOrderPO;
import java.time.LocalDateTime;

public interface AbnormalPoolService {

    /** 异常池处置动作（04 §6.3）：以支付为准结案 / 挂账结案 / 转退款待办。 */
    enum Disposition {
        /** 以支付成功为准，关闭异常单（关单回调与支付成功冲突时使用）。 */
        KEEP_PAID,
        /** 挂账：账面先记差异，等对账/财务处理，异常单结案。 */
        WRITE_OFF,
        /** 转退款待办：不自动退款，异常单置 RESOLVED，由退款流程推进。 */
        REFUND_PENDING
    }

    public PageResult<AbnormalOrderPO> page(String tenantId, String poolType, String status, int page, int pageSize);
    public AbnormalOrderPO open(String payNo, String tenantId, String poolType);
    /** F04：带渠道实收金额的入口（失败×成功补入账与退款需要）。 */
    public AbnormalOrderPO open(String payNo, String tenantId, String poolType,
                                Long channelAmountFen);
    public int autoCloseExpired(LocalDateTime now);
    public AbnormalOrderPO close(String tenantId, String payNo, String poolType, String resolution, String reasonCode, String handler);

    /**
     * S06：关单/撤销失败计数（§9.5"关单失败重试超 3 次仍继续"禁止）。
     * 首次失败开 {@code PAY_CLOSE_FAIL} 池单，之后每次失败 {@code query_count} +1；
     * 返回累计失败次数。计数以异常池单为准，跨任务轮次持久。
     *
     * @param failReason 最近一次失败原因（写入 reason_code，超长截断）
     */
    int bumpCloseFailure(String tenantId, String payNo, String failReason);

    /**
     * S06：该单关单自动重试是否已耗尽（{@code PAY_CLOSE_FAIL} 池单 {@code query_count} ≥ 上限）。
     * 耗尽后自动任务跳过该单，等人工处置或人工关单；由 {@link #bumpCloseFailure} 的池单承载。
     */
    boolean closeRetryExhausted(String tenantId, String payNo);

    /** S06：关单自动重试上限（§9.5：重试超 3 次仍继续是绝对禁止项）。 */
    int CLOSE_RETRY_LIMIT = 3;

    /**
     * 人工处置：一次给出结论并留痕（handler/reasonCode），避免 OPEN 单只能等 24h 自动 IGNORED。
     *
     * @param disposition 处置动作，见 {@link Disposition}
     */
    public AbnormalOrderPO dispose(String tenantId, String payNo, String poolType,
                                   Disposition disposition, String reasonCode, String handler);
}
