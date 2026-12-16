package com.pay.milipay.recon.controller.dto;

import com.pay.milipay.contracts.dict.BillStatusDisplay;
import com.pay.milipay.recon.repository.model.ReconDisputeCasePO;
import java.time.LocalDateTime;
import java.util.List;

/** S08：争议案件展示对象（Controller 不回 PO，ArchUnit 门禁要求）。 */
public record DisputeCaseVo(String caseNo, String tenantId, String caseType, String payNo,
                            Long frozenAmount, LocalDateTime firstRespDeadline,
                            LocalDateTime firstRespAt, String evidenceRef, String status,
                            String conclusion, Long releasedAmount, Long deductedAmount,
                            LocalDateTime closedAt, String statusDisplay,
                            String statusDisplayGroup) {

    public static DisputeCaseVo of(ReconDisputeCasePO po) {
        if (po == null) {
            return null;
        }
        BillStatusDisplay.Display display = BillStatusDisplay.dispute(po.status);
        return new DisputeCaseVo(po.caseNo, po.tenantId, po.caseType,
                po.payNo, po.frozenAmount, po.firstRespDeadline, po.firstRespAt, po.evidenceRef,
                po.status, po.conclusion, po.releasedAmount, po.deductedAmount, po.closedAt,
                display.label(), display.group());
    }

    public static List<DisputeCaseVo> ofList(List<ReconDisputeCasePO> list) {
        return list == null ? List.of() : list.stream().map(DisputeCaseVo::of).toList();
    }
}
