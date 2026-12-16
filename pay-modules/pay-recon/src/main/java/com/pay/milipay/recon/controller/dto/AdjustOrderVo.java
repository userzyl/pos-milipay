package com.pay.milipay.recon.controller.dto;

import com.pay.milipay.recon.repository.model.AdjustOrderPO;
import java.time.LocalDateTime;

/** S08：调账单展示对象（Controller 不回 PO）。 */
public record AdjustOrderVo(String adjustNo, String tenantId, String bizType, String refNo,
                            String direction, Long amount, String reasonCode, String status,
                            String reviewer1, String reviewer2, LocalDateTime executedAt,
                            String voucherNo) {

    public static AdjustOrderVo of(AdjustOrderPO po) {
        return po == null ? null : new AdjustOrderVo(po.adjustNo, po.tenantId, po.bizType,
                po.refNo, po.direction, po.amount, po.reasonCode, po.status, po.reviewer1,
                po.reviewer2, po.executedAt, po.voucherNo);
    }
}
