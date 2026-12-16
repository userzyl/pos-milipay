package com.pay.milipay.recon.repository.impl;

import com.pay.milipay.recon.repository.AdjustOrderRepository;
import com.pay.milipay.recon.repository.model.AdjustOrderPO;
import com.pay.milipay.recon.mapper.AdjustOrderMapper;
import com.pay.milipay.recon.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class AdjustOrderRepositoryImpl extends AbstractRepository<AdjustOrderPO, AdjustOrderMapper> implements AdjustOrderRepository {

    public AdjustOrderRepositoryImpl(AdjustOrderMapper mapper) {
        super(mapper);
    }
}
