package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.SettlementAccountRepository;
import com.pay.milipay.merchant.repository.model.SettlementAccountPO;
import com.pay.milipay.merchant.mapper.SettlementAccountMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class SettlementAccountRepositoryImpl extends AbstractRepository<SettlementAccountPO, SettlementAccountMapper> implements SettlementAccountRepository {

    public SettlementAccountRepositoryImpl(SettlementAccountMapper mapper) {
        super(mapper);
    }

    @Override
    public SettlementAccountPO selectEffectiveForUpdate(String tenantId, String ownerType, String ownerNo) {
        return mapper.selectEffectiveForUpdate(tenantId, ownerType, ownerNo);
    }

    @Override
    public SettlementAccountPO selectPendingForUpdate(String tenantId, String ownerType, String ownerNo) {
        return mapper.selectPendingForUpdate(tenantId, ownerType, ownerNo);
    }

    @Override
    public SettlementAccountPO selectByAccountId(String tenantId, String accountId) {
        return mapper.selectByAccountId(tenantId, accountId);
    }

    @Override
    public java.util.List<SettlementAccountPO> selectPendingByTenant(String tenantId) {
        return mapper.selectPendingByTenant(tenantId);
    }

    @Override
    public java.time.LocalDateTime selectLastAppliedAt(String tenantId, String ownerType,
                                                      String ownerNo) {
        return mapper.selectLastAppliedAt(tenantId, ownerType, ownerNo);
    }
}
