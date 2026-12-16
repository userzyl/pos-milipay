package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.mapper.JobDefinitionMapper;
import com.pay.milipay.govern.repository.JobDefinitionRepository;
import com.pay.milipay.govern.repository.model.JobDefinitionPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class JobDefinitionRepositoryImpl
        extends AbstractRepository<JobDefinitionPO, JobDefinitionMapper>
        implements JobDefinitionRepository {

    public JobDefinitionRepositoryImpl(JobDefinitionMapper mapper) {
        super(mapper);
    }
}
