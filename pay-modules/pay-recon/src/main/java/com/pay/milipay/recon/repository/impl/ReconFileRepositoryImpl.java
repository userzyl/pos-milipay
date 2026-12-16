package com.pay.milipay.recon.repository.impl;

import com.pay.milipay.recon.repository.ReconFileRepository;
import com.pay.milipay.recon.repository.model.ReconFilePO;
import com.pay.milipay.recon.mapper.ReconFileMapper;
import com.pay.milipay.recon.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconFileRepositoryImpl extends AbstractRepository<ReconFilePO, ReconFileMapper> implements ReconFileRepository {

    public ReconFileRepositoryImpl(ReconFileMapper mapper) {
        super(mapper);
    }
}
