package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.mapper.SourceMigrationMapper;
import com.pay.milipay.channel.repository.SourceMigrationRepository;
import com.pay.milipay.channel.repository.model.SourceMigrationPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class SourceMigrationRepositoryImpl
        extends AbstractRepository<SourceMigrationPO, SourceMigrationMapper>
        implements SourceMigrationRepository {

    public SourceMigrationRepositoryImpl(SourceMigrationMapper mapper) {
        super(mapper);
    }
}
