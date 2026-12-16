package com.pay.milipay.recon.service;

import com.pay.milipay.recon.repository.model.ReconBatchPO;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public interface ReconService {

    public record Line(String tenantId, String mchNo, String payNo, String channelTradeNo,
                       long amount, long fee, String status, String outTradeNo) {
        /** 兼容既有构造：无 out_trade_no 时按 payNo/channelTradeNo 归并。 */
        public Line(String tenantId, String mchNo, String payNo, String channelTradeNo,
                    long amount, long fee, String status) {
            this(tenantId, mchNo, payNo, channelTradeNo, amount, fee, status, null);
        }
    }
    public record StartCommand(String channelCode, LocalDate settleDate, int roundNo,
                               String fileRef, String operator) {
    }
    public record ReconcileCommand(String batchNo, List<Line> platform, List<Line> channel) {
    }
    /** FIN-03：差异五动作；action=SUPPLEMENT/HOLD/WRITE_OFF/IGNORE/TRANSFER_MANUAL。 */
    public record HandleCommand(String diffNo, String action, String reasonCode, String evidenceRef,
                                String handler, Long confirmationId,
                                java.time.LocalDateTime holdExpectAt, String writeoffOwner,
                                String ignoreReason, String manualTicketNo, String manualOwner) {
        /** 兼容旧调用：新增强制项按动作校验时给出明确缺失提示。 */
        public HandleCommand(String diffNo, String action, String reasonCode, String evidenceRef,
                             String handler, Long confirmationId) {
            this(diffNo, action, reasonCode, evidenceRef, handler, confirmationId,
                    null, null, null, null, null);
        }
    }

    /** F01：差异处置前置（返回是否需复核与确认单 id）。 */
    public record PrepareCommand(String diffNo, String handler) {
    }

    /** F01：金额只认差异单差额；阈值平台默认 + 租户覆盖。 */
    public record PrepareView(boolean requiresReview, Long confirmationId, long amountFen,
                              long thresholdFen) {
    }
    public ReconBatchPO start(StartCommand command);
    public ReconBatchPO nextRound(String batchNo);
    public ReconBatchPO reconcile(ReconcileCommand command);
    public com.pay.milipay.recon.repository.model.ReconDiffPO handle(HandleCommand command);

    /** F01：处置前置，按差异单差额与阈值判断是否需复核，需要则发起确认单。 */
    PrepareView prepare(PrepareCommand command);
    public int autoCloseExpired(LocalDateTime now);

    /**
     * §11.1 汇总级（按月）：按渠道 × 月聚合已有日批次汇总，回答“总数对不对”，
     * 与账期/发票对齐。只读聚合，不新写对账结果（对账结果只能新增批次）。
     */
    /** §11.1 月度汇总：按商户聚合，与账期/发票对齐（服务层 DTO，控制器不返回持久化对象）。 */
    record MonthlySummary(String mchNo, int platformCnt, long platformAmount, int channelCnt,
                          long channelAmount, long delta, boolean balanced) {
    }

    public List<MonthlySummary> monthlySummary(
            String tenantId, String channelCode, java.time.YearMonth month);

    /** 差异“已登记”出口：知道有这笔但暂时处理不了，属正常出口，可重新打开。 */
    public com.pay.milipay.recon.repository.model.ReconDiffPO register(String tenantId, String diffNo,
                                                                      String reasonCode, String handler);
}
