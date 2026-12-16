package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.ApprovalNodeRepository;
import com.pay.milipay.govern.repository.model.ApprovalNodePO;
import com.pay.milipay.govern.mapper.ApprovalNodeMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ApprovalNodeRepositoryImpl extends AbstractRepository<ApprovalNodePO, ApprovalNodeMapper> implements ApprovalNodeRepository {

    public ApprovalNodeRepositoryImpl(ApprovalNodeMapper mapper) {
        super(mapper);
    }
}
