package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.mapper.ApplymentMapper;
import com.pay.milipay.merchant.repository.ApplymentRepository;
import com.pay.milipay.merchant.repository.model.ApplymentPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class ApplymentRepositoryImpl
        extends AbstractRepository<ApplymentPO, ApplymentMapper>
        implements ApplymentRepository {

    private final ApplymentMapper mapper;

    public ApplymentRepositoryImpl(ApplymentMapper mapper) {
        super(mapper);
        this.mapper = mapper;
    }

    @Override
    public ApplymentPO selectLatestByMch(String tenantId, String mchNo) {
        return mapper.selectLatestByMch(tenantId, mchNo);
    }
}
