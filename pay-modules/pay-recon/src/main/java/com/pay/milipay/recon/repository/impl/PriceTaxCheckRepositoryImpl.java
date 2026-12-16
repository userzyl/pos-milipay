package com.pay.milipay.recon.repository.impl;

import com.pay.milipay.recon.repository.PriceTaxCheckRepository;
import com.pay.milipay.recon.repository.model.PriceTaxCheckPO;
import com.pay.milipay.recon.mapper.PriceTaxCheckMapper;
import com.pay.milipay.recon.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class PriceTaxCheckRepositoryImpl extends AbstractRepository<PriceTaxCheckPO, PriceTaxCheckMapper> implements PriceTaxCheckRepository {

    public PriceTaxCheckRepositoryImpl(PriceTaxCheckMapper mapper) {
        super(mapper);
    }
}
