package com.pay.milipay.settle.repository.impl;

import com.pay.milipay.settle.repository.InvoiceRepository;
import com.pay.milipay.settle.repository.model.InvoicePO;
import com.pay.milipay.settle.mapper.InvoiceMapper;
import com.pay.milipay.settle.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class InvoiceRepositoryImpl extends AbstractRepository<InvoicePO, InvoiceMapper> implements InvoiceRepository {

    public InvoiceRepositoryImpl(InvoiceMapper mapper) {
        super(mapper);
    }
}
