package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.SecurityEventLogRepository;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.model.SecurityEventLogPO;
import com.pay.milipay.govern.mapper.SecurityEventLogMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class SecurityEventLogRepositoryImpl extends AbstractRepository<SecurityEventLogPO, SecurityEventLogMapper>
        implements SecurityEventLogRepository {

    public SecurityEventLogRepositoryImpl(SecurityEventLogMapper mapper) {
        super(mapper);
    }

    private Query<SecurityEventLogPO> where(String tenantId, String operator, String keyword,
                                            LocalDateTime from, LocalDateTime to) {
        Query<SecurityEventLogPO> query = new Query<>();
        if (tenantId != null && !tenantId.isBlank()) {
            query.eq("tenant_id", tenantId);
        }
        if (operator != null && !operator.isBlank()) {
            query.eq("subject", operator);
        }
        if (keyword != null && !keyword.isBlank()) {
            query.and(q -> q.like("summary", keyword).or().like("event_type", keyword));
        }
        if (from != null) {
            query.ge("created_at", from);
        }
        if (to != null) {
            query.le("created_at", to);
        }
        return query;
    }

    @Override
    public List<SecurityEventLogPO> search(String tenantId, String operator, String keyword, String result,
                                           LocalDateTime from, LocalDateTime to, int offset, int size) {
        return selectList(where(tenantId, operator, keyword, from, to)
                .orderByDesc("created_at", "id")
                .last("LIMIT " + size + " OFFSET " + offset));
    }

    @Override
    public long searchCount(String tenantId, String operator, String keyword, String result,
                            LocalDateTime from, LocalDateTime to) {
        Long count = selectCount(where(tenantId, operator, keyword, from, to));
        return count == null ? 0L : count;
    }
}
