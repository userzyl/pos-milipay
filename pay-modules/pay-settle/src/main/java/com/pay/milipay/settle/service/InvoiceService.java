package com.pay.milipay.settle.service;

import com.pay.milipay.settle.repository.model.InvoicePO;
import java.util.List;

public interface InvoiceService {

    /** 服务商发票申请：只允许 BLUE，落 APPLIED，金额绑定结算账期；requestNo 幂等键可空。 */
    public InvoicePO apply(String tenantId, String scope, String period, long amount,
                           int taxRateBp, String buyerName, String requestNo);
    /** 平台开具：RED 红冲直接开具；BLUE 必须走申请后 issueApplied。 */
    public InvoicePO issue(String tenantId, String type, String originNo, String scope, String period, long amount, int taxRateBp, String buyerName);
    /** 审核：APPLIED/APPROVING → APPROVED（通过）或 VOIDED（驳回）；审核态不可改金额。 */
    public InvoicePO review(String tenantId, String invoiceNo, boolean approved,
                            String remark, String reviewer);
    /** 审核后开具：APPLIED/APPROVING/APPROVED → ISSUED。 */
    public InvoicePO issueApplied(String tenantId, String invoiceNo);
    public InvoicePO deliver(String tenantId, String invoiceNo);
    /** 作废：仅限未交付且当月；已交付只能红冲。 */
    public InvoicePO voidInvoice(String tenantId, String invoiceNo, String reason, String operator);
    /** §11.5 价税巡检四项：恒等式/税率类目/历史税率未改写/发票与结算金额一致；返回失败项数。 */
    public int inspectPeriod(String tenantId, String period);
    public InvoicePO detail(String tenantId, String invoiceNo);
    /** 服务商列表：tenant 空即拒绝（B3B-P3-7）。 */
    public List<InvoicePO> list(String tenantId);
    /** 平台运营跨租户列表。 */
    public List<InvoicePO> listAll();
}
