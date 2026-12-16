package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.LifecycleScopeRepository;
import com.pay.milipay.govern.mapper.LifecycleScopeMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class LifecycleScopeRepositoryImpl implements LifecycleScopeRepository {

    private final LifecycleScopeMapper mapper;

    public LifecycleScopeRepositoryImpl(LifecycleScopeMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<String> findAccountNos(String tenantId) {
        return mapper.findAccountNos(tenantId);
    }

    @Override
    public int cleanupOutbox(String tenantId, java.time.LocalDateTime before) {
        return mapper.cleanupOutbox(tenantId, before);
    }

    @Override
    public int destroyOutbox(String tenantId) {
        return mapper.destroyOutbox(tenantId);
    }

    @Override
    public int insertDestroyRecordWithProof(String destroyNo, String dataScope, int rowCnt, String approvalNo, String verifyRef) {
        return mapper.insertDestroyRecordWithProof(destroyNo, dataScope, rowCnt, approvalNo, verifyRef);
    }
}
