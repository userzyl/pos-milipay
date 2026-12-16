package com.pay.milipay.settle.repository.impl;

import com.pay.milipay.settle.repository.SplitReceiverRepository;
import com.pay.milipay.settle.repository.model.SplitReceiverPO;
import com.pay.milipay.settle.mapper.SplitReceiverMapper;
import com.pay.milipay.settle.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SplitReceiverRepositoryImpl extends AbstractRepository<SplitReceiverPO, SplitReceiverMapper> implements SplitReceiverRepository {

    public SplitReceiverRepositoryImpl(SplitReceiverMapper mapper) {
        super(mapper);
    }
}
