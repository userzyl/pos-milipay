package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.mapper.SourceMapper;
import com.pay.milipay.channel.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class SourceRepositoryImpl extends AbstractRepository<SourcePO, SourceMapper> implements SourceRepository {

    private final SourceMapper sourceMapper;

    public SourceRepositoryImpl(SourceMapper mapper) {
        super(mapper);
        this.sourceMapper = mapper;
    }

    @Override
    public String selectOwnerBySourceNo(String sourceNo) {
        return sourceMapper.selectOwnerBySourceNo(sourceNo);
    }

    @Override
    public java.util.List<SourcePO> selectByOwnerTenant(String ownerTenantId) {
        return sourceMapper.selectByOwnerTenant(ownerTenantId);
    }

    @Override
    public SourcePO selectBySourceNo(String sourceNo) {
        return sourceMapper.selectBySourceNo(sourceNo);
    }

    @Override
    public java.util.List<String> selectOpenScenes(String sourceNo) {
        return sourceMapper.selectOpenScenes(sourceNo);
    }
}
