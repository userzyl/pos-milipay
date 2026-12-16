package com.pay.milipay.trade.repository.impl;

import com.pay.milipay.trade.mapper.QueryScheduleMapper;
import com.pay.milipay.trade.repository.QueryScheduleRepository;
import com.pay.milipay.trade.repository.model.QuerySchedulePO;
import java.time.LocalDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class QueryScheduleRepositoryImpl
        extends AbstractRepository<QuerySchedulePO, QueryScheduleMapper>
        implements QueryScheduleRepository {

    private final QueryScheduleMapper mapper;

    public QueryScheduleRepositoryImpl(QueryScheduleMapper mapper) {
        super(mapper);
        this.mapper = mapper;
    }

    @Override
    public QuerySchedulePO selectByPayNo(String tenantId, String payNo) {
        return mapper.selectByPayNo(tenantId, payNo);
    }

    @Override
    public int advance(String tenantId, String payNo, int stage, LocalDateTime nextQueryAt,
                       int exhausted) {
        return mapper.advance(tenantId, payNo, stage, nextQueryAt, exhausted);
    }
}
