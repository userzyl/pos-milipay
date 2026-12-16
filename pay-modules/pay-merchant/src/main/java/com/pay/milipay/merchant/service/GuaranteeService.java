package com.pay.milipay.merchant.service;

import com.pay.milipay.merchant.repository.model.GuaranteeFlowPO;

/** FIN-09：保证金台账四动作 + 可用/缺口。 */
public interface GuaranteeService {

    record GuaranteeView(long amount, long frozen, long deducted, long refunded,
                         long available, long required, long shortfall) {
    }

    GuaranteeView view(String tenantId, String spNo);

    GuaranteeFlowPO pay(String tenantId, String spNo, long amountFen, String refNo, String operator);

    GuaranteeFlowPO freeze(String tenantId, String spNo, long amountFen, String refNo, String operator);

    GuaranteeFlowPO deduct(String tenantId, String spNo, long amountFen, String refNo,
                           String approvalNo, String operator);

    GuaranteeFlowPO refund(String tenantId, String spNo, long amountFen, String refNo,
                           String approvalNo, String operator);
}
