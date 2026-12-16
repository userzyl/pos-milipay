package com.pay.milipay.recon.repository.impl;

import com.pay.milipay.recon.repository.ReconDiffRepository;
import com.pay.milipay.recon.repository.model.ReconDiffPO;
import com.pay.milipay.recon.mapper.ReconDiffMapper;
import com.pay.milipay.recon.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconDiffRepositoryImpl extends AbstractRepository<ReconDiffPO, ReconDiffMapper> implements ReconDiffRepository {

    public ReconDiffRepositoryImpl(ReconDiffMapper mapper) {
        super(mapper);
    }
}
