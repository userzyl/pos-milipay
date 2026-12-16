package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.LoginLogRepository;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.model.LoginLogPO;
import com.pay.milipay.govern.mapper.LoginLogMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class LoginLogRepositoryImpl extends AbstractRepository<LoginLogPO, LoginLogMapper>
        implements LoginLogRepository {

    public LoginLogRepositoryImpl(LoginLogMapper mapper) {
        super(mapper);
    }

    private Query<LoginLogPO> where(String tenantId, String operator, String keyword, String result,
                                    LocalDateTime from, LocalDateTime to) {
        Query<LoginLogPO> query = new Query<>();
        if (tenantId != null && !tenantId.isBlank()) {
            query.eq("tenant_id", tenantId);
        }
        if (operator != null && !operator.isBlank()) {
            query.eq("user_id", operator);
        }
        if (result != null && !result.isBlank()) {
            query.eq("result", result);
        }
        if (keyword != null && !keyword.isBlank()) {
            query.and(q -> q.like("user_id", keyword).or().like("ip", keyword));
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
    public List<LoginLogPO> search(String tenantId, String operator, String keyword, String result,
                                   LocalDateTime from, LocalDateTime to, int offset, int size) {
        return selectList(where(tenantId, operator, keyword, result, from, to)
                .orderByDesc("created_at", "id")
                .last("LIMIT " + size + " OFFSET " + offset));
    }

    @Override
    public long searchCount(String tenantId, String operator, String keyword, String result,
                            LocalDateTime from, LocalDateTime to) {
        Long count = selectCount(where(tenantId, operator, keyword, result, from, to));
        return count == null ? 0L : count;
    }
}
