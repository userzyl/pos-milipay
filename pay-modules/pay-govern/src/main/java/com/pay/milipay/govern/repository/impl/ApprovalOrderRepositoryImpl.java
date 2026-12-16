package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.ApprovalOrderRepository;
import com.pay.milipay.govern.repository.model.ApprovalOrderPO;
import com.pay.milipay.govern.mapper.ApprovalOrderMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ApprovalOrderRepositoryImpl extends AbstractRepository<ApprovalOrderPO, ApprovalOrderMapper> implements ApprovalOrderRepository {

    public ApprovalOrderRepositoryImpl(ApprovalOrderMapper mapper) {
        super(mapper);
    }
}
