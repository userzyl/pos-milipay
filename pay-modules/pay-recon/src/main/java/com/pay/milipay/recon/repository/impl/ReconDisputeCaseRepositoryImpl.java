package com.pay.milipay.recon.repository.impl;

import com.pay.milipay.recon.mapper.ReconDisputeCaseMapper;
import com.pay.milipay.recon.repository.ReconDisputeCaseRepository;
import com.pay.milipay.recon.repository.model.ReconDisputeCasePO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconDisputeCaseRepositoryImpl extends AbstractRepository<ReconDisputeCasePO, ReconDisputeCaseMapper>
        implements ReconDisputeCaseRepository {

    public ReconDisputeCaseRepositoryImpl(ReconDisputeCaseMapper mapper) {
        super(mapper);
    }
}
