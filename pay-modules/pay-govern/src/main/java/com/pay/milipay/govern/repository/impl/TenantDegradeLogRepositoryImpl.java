package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.mapper.TenantDegradeLogMapper;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.TenantDegradeLogRepository;
import com.pay.milipay.govern.repository.model.TenantDegradeLogPO;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

/** {@inheritDoc} 只实现 insert / 查；不提供 update / delete。 */
@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class TenantDegradeLogRepositoryImpl implements TenantDegradeLogRepository {

    private final TenantDegradeLogMapper mapper;

    public TenantDegradeLogRepositoryImpl(TenantDegradeLogMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public int insert(TenantDegradeLogPO po) {
        return mapper.insert(po);
    }

    @Override
    public TenantDegradeLogPO latest(String tenantId) {
        return mapper.selectOne(new Query<TenantDegradeLogPO>()
                .eq("tenant_id", tenantId)
                .orderByDesc("id").last("LIMIT 1").toWrapper());
    }

    @Override
    public List<TenantDegradeLogPO> history(String tenantId, int limit) {
        int size = limit <= 0 ? 50 : Math.min(limit, 200);
        return mapper.selectList(new Query<TenantDegradeLogPO>()
                .eq("tenant_id", tenantId)
                .orderByDesc("id").last("LIMIT " + size).toWrapper());
    }
}
