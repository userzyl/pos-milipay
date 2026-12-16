package com.pay.milipay.recon.repository.impl;

import com.pay.milipay.recon.repository.ReconBatchRepository;
import com.pay.milipay.recon.repository.model.ReconBatchPO;
import com.pay.milipay.recon.mapper.ReconBatchMapper;
import com.pay.milipay.recon.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconBatchRepositoryImpl extends AbstractRepository<ReconBatchPO, ReconBatchMapper> implements ReconBatchRepository {

    public ReconBatchRepositoryImpl(ReconBatchMapper mapper) {
        super(mapper);
    }
}
