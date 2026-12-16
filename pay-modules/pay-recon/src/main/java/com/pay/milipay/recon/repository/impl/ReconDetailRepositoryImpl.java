package com.pay.milipay.recon.repository.impl;

import com.pay.milipay.recon.repository.ReconDetailRepository;
import com.pay.milipay.recon.repository.model.ReconDetailPO;
import com.pay.milipay.recon.mapper.ReconDetailMapper;
import com.pay.milipay.recon.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconDetailRepositoryImpl extends AbstractRepository<ReconDetailPO, ReconDetailMapper> implements ReconDetailRepository {

    public ReconDetailRepositoryImpl(ReconDetailMapper mapper) {
        super(mapper);
    }
}
