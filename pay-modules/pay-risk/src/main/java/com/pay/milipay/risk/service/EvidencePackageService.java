package com.pay.milipay.risk.service;

import com.pay.milipay.risk.repository.model.EvidencePackagePO;
import java.util.List;

public interface EvidencePackageService {

    public record GenerateCommand(String tenantId, String holdNo, String scope, Integer rowCnt,
                                  String fileRef, String fileHash, String generatedBy,
                                  String approvedBy, String purpose, List<String> generatorRoles) {
    }
    public EvidencePackagePO generate(GenerateCommand command);
    public List<EvidencePackagePO> list(String tenantId, String holdNo);
}
