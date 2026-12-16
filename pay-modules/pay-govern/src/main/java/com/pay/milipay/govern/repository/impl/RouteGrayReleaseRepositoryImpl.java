package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.mapper.RouteGrayReleaseMapper;
import com.pay.milipay.govern.repository.RouteGrayReleaseRepository;
import com.pay.milipay.govern.repository.model.RouteGrayReleasePO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class RouteGrayReleaseRepositoryImpl
        extends AbstractRepository<RouteGrayReleasePO, RouteGrayReleaseMapper>
        implements RouteGrayReleaseRepository {

    public RouteGrayReleaseRepositoryImpl(RouteGrayReleaseMapper mapper) {
        super(mapper);
    }
}
