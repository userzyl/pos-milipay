package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.AccessLogRepository;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.model.AccessLogPO;
import com.pay.milipay.govern.mapper.AccessLogMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;

/** access_log 无 tenant_id 列（登录审计按账号/IP 维度），tenantId 条件不生效。 */
@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class AccessLogRepositoryImpl extends AbstractRepository<AccessLogPO, AccessLogMapper>
        implements AccessLogRepository {

    public AccessLogRepositoryImpl(AccessLogMapper mapper) {
        super(mapper);
    }

    private Query<AccessLogPO> where(String operator, String keyword, String result,
                                     LocalDateTime from, LocalDateTime to) {
        Query<AccessLogPO> query = new Query<>();
        if (operator != null && !operator.isBlank()) {
            query.eq("account", operator);
        }
        if (result != null && !result.isBlank()) {
            query.eq("result", result);
        }
        if (keyword != null && !keyword.isBlank()) {
            query.and(q -> q.like("account", keyword).or().like("client_ip", keyword));
        }
        if (from != null) {
            query.ge("login_at", from);
        }
        if (to != null) {
            query.le("login_at", to);
        }
        return query;
    }

    @Override
    public List<AccessLogPO> search(String tenantId, String operator, String keyword, String result,
                                    LocalDateTime from, LocalDateTime to, int offset, int size) {
        return selectList(where(operator, keyword, result, from, to)
                .orderByDesc("login_at", "id")
                .last("LIMIT " + size + " OFFSET " + offset));
    }

    @Override
    public long searchCount(String tenantId, String operator, String keyword, String result,
                            LocalDateTime from, LocalDateTime to) {
        Long count = selectCount(where(operator, keyword, result, from, to));
        return count == null ? 0L : count;
    }
}
