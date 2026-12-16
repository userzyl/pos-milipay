package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.JobShardRepository;
import com.pay.milipay.govern.repository.model.JobShardPO;
import com.pay.milipay.govern.mapper.JobShardMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class JobShardRepositoryImpl extends AbstractRepository<JobShardPO, JobShardMapper> implements JobShardRepository {

    public JobShardRepositoryImpl(JobShardMapper mapper) {
        super(mapper);
    }
}
