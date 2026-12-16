package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.mapper.SourceStatusLogMapper;
import com.pay.milipay.channel.repository.SourceStatusLogRepository;
import com.pay.milipay.channel.repository.model.SourceStatusLogPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class SourceStatusLogRepositoryImpl
        extends AbstractRepository<SourceStatusLogPO, SourceStatusLogMapper>
        implements SourceStatusLogRepository {

    public SourceStatusLogRepositoryImpl(SourceStatusLogMapper mapper) {
        super(mapper);
    }
}
