package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.mapper.OpLogMapper;
import com.pay.milipay.govern.repository.OpLogRepository;
import com.pay.milipay.govern.repository.model.OpLogPO;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

/**
 * op_log 仓储实现。只有 insert 与只读查询——写方法缺失是刻意设计（§15.6.4）。
 */
@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class OpLogRepositoryImpl implements OpLogRepository {

    private final OpLogMapper mapper;

    public OpLogRepositoryImpl(OpLogMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public int insert(OpLogPO po) {
        return mapper.insert(po);
    }

    @Override
    public List<OpLogPO> search(String tenantId, String operator, String module, String action,
                                String keyword, LocalDateTime from, LocalDateTime to,
                                int offset, int limit) {
        return mapper.search(tenantId, operator, module, action, keyword, from, to, offset, limit);
    }

    @Override
    public long searchCount(String tenantId, String operator, String module, String action,
                            String keyword, LocalDateTime from, LocalDateTime to) {
        return mapper.searchCount(tenantId, operator, module, action, keyword, from, to);
    }

    @Override
    public List<OpLogPO> searchFund(String tenantId, String operator, String module,
                                    String action, String keyword, LocalDateTime from,
                                    LocalDateTime to, int offset, int limit) {
        return mapper.searchFund(tenantId, operator, module, action, keyword, from, to,
                offset, limit);
    }

    @Override
    public long searchFundCount(String tenantId, String operator, String module, String action,
                                String keyword, LocalDateTime from, LocalDateTime to) {
        return mapper.searchFundCount(tenantId, operator, module, action, keyword, from, to);
    }

    @Override
    public OpLogPO findByIdScoped(Long id, String tenantId) {
        return mapper.findByIdScoped(id, tenantId);
    }

    @Override
    public List<OpLogPO> byTraceId(String traceId) {
        return mapper.byTraceId(traceId);
    }

    @Override
    public OpLogPO lastChainEntry(String tenantId) {
        return mapper.lastChainEntry(tenantId);
    }

    @Override
    public List<OpLogPO> chainSegment(String tenantId, long fromLogNo, int limit) {
        return mapper.chainSegment(tenantId, fromLogNo, limit);
    }
}
