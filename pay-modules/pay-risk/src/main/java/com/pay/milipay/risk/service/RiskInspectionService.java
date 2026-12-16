package com.pay.milipay.risk.service;

import com.pay.milipay.risk.repository.model.RiskInspectionPO;
import java.time.LocalDateTime;
import java.util.List;

public interface RiskInspectionService {

    public record InspectCommand(String tenantId, String mchNo, String inspectType, String triggerRef,
                                 String result, String findings, String inspector,
                                 LocalDateTime inspectedAt) {
    }
    public RiskInspectionPO create(InspectCommand command);
    public List<RiskInspectionPO> list(String tenantId, String mchNo);
}
