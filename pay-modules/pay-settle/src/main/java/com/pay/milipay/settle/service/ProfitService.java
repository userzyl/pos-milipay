package com.pay.milipay.settle.service;

import com.pay.milipay.settle.repository.model.ProfitBillPO;
import com.pay.milipay.settle.repository.model.ProfitOrderPO;
import java.util.List;

public interface ProfitService {

    public ProfitOrderPO calculate(String tenantId, String period, String spNo, int level, long baseAmount, int rateBp, String ruleVersion);
    /** FIN-07：≤3 级逐级递减、合计≤服务商应得；支持负数冲减。 */
    public record ChainShare(int level, int rateBp, long baseAmountFen) {
    }
    public List<ProfitOrderPO> calculateChain(String tenantId, String period, String spNo,
                                              List<ChainShare> shares,
                                              long serviceProviderEntitlementFen,
                                              String ruleVersion);
    public ProfitOrderPO confirm(String tenantId, String profitNo, String confirmedBy);
    public ProfitBillPO createBill(String tenantId, String profitNo, String payChannel);
    public ProfitBillPO markPaid(String tenantId, String billNo, String voucherNo);
    /** F10：存量"转余额"账单清单（冻结待处理）。 */
    public List<ProfitBillPO> listLegacyBalance();
    /** F10：存量 BALANCE 改派为 BANK/OFFSET（双人确认后）。 */
    public ProfitBillPO reassignLegacyBalance(String tenantId, String billNo, String payChannel,
                                              Long confirmationId, String operator);
    /** S09：同上，携带审批单号（审批通过后执行 + markExecuted 防重放）。 */
    public ProfitBillPO reassignLegacyBalance(String tenantId, String billNo, String payChannel,
                                              Long confirmationId, String operator, String approvalNo);
    /** F10：无法确认的存量 BALANCE 作废。 */
    public ProfitBillPO voidLegacyBalance(String tenantId, String billNo, Long confirmationId,
                                          String operator);
    /** S09：同上，携带审批单号（审批通过后执行 + markExecuted 防重放）。 */
    public ProfitBillPO voidLegacyBalance(String tenantId, String billNo, Long confirmationId,
                                          String operator, String approvalNo);
    public List<ProfitOrderPO> list(String tenantId);
    public List<ProfitOrderPO> listAll();
    public ProfitOrderPO detail(String tenantId, String profitNo);
    public record ProfitSummary(long pendingAmountFen, long pendingCount) {}
    public ProfitSummary summaryBySp(String tenantId, String spNo);
}
