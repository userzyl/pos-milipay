package com.pay.milipay.risk.service;

import com.pay.milipay.risk.repository.model.LegalHoldPO;
import java.util.List;

public interface LegalHoldService {

    public record RegisterCommand(String tenantId, String scopeType, String scopeRef, String reason,
                                  String authority, String docRef, String blockTargets) {
    }
    public LegalHoldPO register(RegisterCommand command);
    public LegalHoldPO release(String holdNo, String approver);
    public List<LegalHoldPO> list(String tenantId, String status);
    public List<LegalHoldPO> activeFor(String tenantId, String scopeType, String scopeRef);
}
