package com.pay.milipay.route.repository.impl;

import com.pay.milipay.route.mapper.SourceAllocationMapper;
import com.pay.milipay.route.repository.SourceAllocationRepository;
import com.pay.milipay.route.repository.model.SourceAllocationPO;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
public class SourceAllocationRepositoryImpl
        extends AbstractRepository<SourceAllocationPO, SourceAllocationMapper>
        implements SourceAllocationRepository {

    private final SourceAllocationMapper mapper;

    public SourceAllocationRepositoryImpl(SourceAllocationMapper mapper) {
        super(mapper);
        this.mapper = mapper;
    }

    @Override
    public List<SourceAllocationPO> selectActiveBySource(String sourceNo) {
        return mapper.selectActiveBySource(sourceNo);
    }
}
