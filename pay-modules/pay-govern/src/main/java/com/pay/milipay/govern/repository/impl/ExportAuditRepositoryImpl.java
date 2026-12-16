package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.ExportAuditRepository;
import com.pay.milipay.govern.repository.model.ExportAuditPO;
import com.pay.milipay.govern.mapper.ExportAuditMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.time.LocalDateTime;
import java.util.List;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ExportAuditRepositoryImpl extends AbstractRepository<ExportAuditPO, ExportAuditMapper> implements ExportAuditRepository {

    public ExportAuditRepositoryImpl(ExportAuditMapper mapper) {
        super(mapper);
    }

    private Query<ExportAuditPO> where(String operator, String keyword, String result,
                                       LocalDateTime from, LocalDateTime to) {
        Query<ExportAuditPO> query = new Query<>();
        if (operator != null && !operator.isBlank()) {
            query.eq("operator", operator);
        }
        if (keyword != null && !keyword.isBlank()) {
            query.and(q -> q.like("export_no", keyword).or().like("audit_no", keyword));
        }
        if ("FAIL".equalsIgnoreCase(result)) {
            query.isNotNull("fail_reason");
        } else if ("SUCCESS".equalsIgnoreCase(result) || "OK".equalsIgnoreCase(result)) {
            query.isNull("fail_reason");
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
    public List<ExportAuditPO> search(String operator, String keyword, String result,
                                      LocalDateTime from, LocalDateTime to, int offset, int size) {
        return selectList(where(operator, keyword, result, from, to)
                .orderByDesc("created_at", "id")
                .last("LIMIT " + size + " OFFSET " + offset));
    }

    @Override
    public long searchCount(String operator, String keyword, String result,
                            LocalDateTime from, LocalDateTime to) {
        Long count = selectCount(where(operator, keyword, result, from, to));
        return count == null ? 0L : count;
    }

    @Override
    public List<ExportAuditPO> searchScoped(String tenantId, String operator, String keyword,
                                            String result, LocalDateTime from, LocalDateTime to,
                                            int offset, int size) {
        return mapper.searchScoped(tenantId, operator, keyword, result, from, to, offset, size);
    }

    @Override
    public long searchScopedCount(String tenantId, String operator, String keyword,
                                  String result, LocalDateTime from, LocalDateTime to) {
        return mapper.countScoped(tenantId, operator, keyword, result, from, to);
    }
}
