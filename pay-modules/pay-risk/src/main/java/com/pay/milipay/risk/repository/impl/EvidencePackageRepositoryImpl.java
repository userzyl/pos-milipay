package com.pay.milipay.risk.repository.impl;

import com.pay.milipay.risk.repository.EvidencePackageRepository;
import com.pay.milipay.risk.repository.model.EvidencePackagePO;
import com.pay.milipay.risk.mapper.EvidencePackageMapper;
import com.pay.milipay.risk.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class EvidencePackageRepositoryImpl extends AbstractRepository<EvidencePackagePO, EvidencePackageMapper> implements EvidencePackageRepository {

    public EvidencePackageRepositoryImpl(EvidencePackageMapper mapper) {
        super(mapper);
    }
}
