package com.pay.milipay.route.repository.impl;

import com.pay.milipay.route.mapper.SourceReservePoolMapper;
import com.pay.milipay.route.repository.SourceReservePoolRepository;
import com.pay.milipay.route.repository.model.SourceReservePoolPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
public class SourceReservePoolRepositoryImpl
        extends AbstractRepository<SourceReservePoolPO, SourceReservePoolMapper>
        implements SourceReservePoolRepository {

    public SourceReservePoolRepositoryImpl(SourceReservePoolMapper mapper) {
        super(mapper);
    }
}
