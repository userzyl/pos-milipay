package com.pay.milipay.risk.service;

import com.pay.milipay.risk.repository.model.DispositionRecordPO;
import java.time.LocalDateTime;
import java.util.List;

public interface DispositionService {

    public record CreateCommand(String tenantId, String mchNo, String operator, String reason,
                                LocalDateTime deadline, String scope, String scopeValue) {
    }
    public DispositionRecordPO create(CreateCommand command);
    public List<DispositionRecordPO> list(String tenantId, String mchNo);
}
