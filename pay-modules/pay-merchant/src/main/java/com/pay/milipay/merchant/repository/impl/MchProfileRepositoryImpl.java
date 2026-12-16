package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.mapper.MchProfileMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MchProfileRepositoryImpl extends AbstractRepository<MchProfilePO, MchProfileMapper> implements MchProfileRepository {

    private final MchProfileMapper mapper;

    public MchProfileRepositoryImpl(MchProfileMapper mapper) {
        super(mapper);
        this.mapper = mapper;
    }

    @Override
    public MchProfilePO selectOwnedMerchant(String mchNo, String spNo) {
        return mapper.selectOwnedMerchant(mchNo, spNo);
    }

    @Override
    public java.util.List<MchProfilePO> selectTenantMismatch() {
        return mapper.selectTenantMismatch();
    }
}
