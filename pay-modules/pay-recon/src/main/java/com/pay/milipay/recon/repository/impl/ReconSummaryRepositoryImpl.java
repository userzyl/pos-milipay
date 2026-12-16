package com.pay.milipay.recon.repository.impl;

import com.pay.milipay.recon.repository.ReconSummaryRepository;
import com.pay.milipay.recon.repository.model.ReconSummaryPO;
import com.pay.milipay.recon.mapper.ReconSummaryMapper;
import com.pay.milipay.recon.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconSummaryRepositoryImpl extends AbstractRepository<ReconSummaryPO, ReconSummaryMapper> implements ReconSummaryRepository {

    public ReconSummaryRepositoryImpl(ReconSummaryMapper mapper) {
        super(mapper);
    }
}
