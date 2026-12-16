package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.LifecycleScopeTenantRepository;
import com.pay.milipay.govern.tenantmapper.LifecycleScopeTenantMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class LifecycleScopeTenantRepositoryImpl implements LifecycleScopeTenantRepository {

    private final LifecycleScopeTenantMapper mapper;

    public LifecycleScopeTenantRepositoryImpl(LifecycleScopeTenantMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<String> findMerchantNos(String tenantId) {
        return mapper.findMerchantNos(tenantId);
    }
}
