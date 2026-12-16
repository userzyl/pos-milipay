package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.ActAsLogRepository;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.model.ActAsLogPO;
import com.pay.milipay.govern.mapper.ActAsLogMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ActAsLogRepositoryImpl extends AbstractRepository<ActAsLogPO, ActAsLogMapper>
        implements ActAsLogRepository {

    public ActAsLogRepositoryImpl(ActAsLogMapper mapper) {
        super(mapper);
    }

    private Query<ActAsLogPO> where(String tenantId, String operator, String keyword,
                                    LocalDateTime from, LocalDateTime to) {
        Query<ActAsLogPO> query = new Query<>();
        if (tenantId != null && !tenantId.isBlank()) {
            query.eq("target_tenant_id", tenantId);
        }
        if (operator != null && !operator.isBlank()) {
            query.eq("operator_id", operator);
        }
        if (keyword != null && !keyword.isBlank()) {
            query.and(q -> q.like("approval_no", keyword).or().like("action_summary", keyword));
        }
        if (from != null) {
            query.ge("start_at", from);
        }
        if (to != null) {
            query.le("start_at", to);
        }
        return query;
    }

    @Override
    public List<ActAsLogPO> search(String tenantId, String operator, String keyword, String result,
                                   LocalDateTime from, LocalDateTime to, int offset, int size) {
        return selectList(where(tenantId, operator, keyword, from, to)
                .orderByDesc("start_at", "id")
                .last("LIMIT " + size + " OFFSET " + offset));
    }

    @Override
    public long searchCount(String tenantId, String operator, String keyword, String result,
                            LocalDateTime from, LocalDateTime to) {
        Long count = selectCount(where(tenantId, operator, keyword, from, to));
        return count == null ? 0L : count;
    }
}
