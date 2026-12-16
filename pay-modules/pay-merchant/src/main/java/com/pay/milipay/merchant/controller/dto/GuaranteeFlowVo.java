package com.pay.milipay.merchant.controller.dto;

import com.pay.milipay.merchant.repository.model.GuaranteeFlowPO;

/** FIN-09 保证金流水响应 VO。 */
public record GuaranteeFlowVo(String flowNo, String tenantId, String spNo, String bizType,
                              long amountFen, long balanceAfterFen, String refNo,
                              String approvalNo, String operator) {

    public static GuaranteeFlowVo of(GuaranteeFlowPO po) {
        if (po == null) {
            return null;
        }
        return new GuaranteeFlowVo(po.flowNo, po.tenantId, po.spNo, po.bizType,
                po.amount == null ? 0L : po.amount,
                po.balanceAfter == null ? 0L : po.balanceAfter,
                po.refNo, po.approvalNo, po.operator);
    }
}
