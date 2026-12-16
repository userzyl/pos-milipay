package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.repository.SourceParamRepository;
import com.pay.milipay.channel.repository.model.SourceParamPO;
import com.pay.milipay.channel.mapper.SourceParamMapper;
import com.pay.milipay.channel.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class SourceParamRepositoryImpl extends AbstractRepository<SourceParamPO, SourceParamMapper> implements SourceParamRepository {

    public SourceParamRepositoryImpl(SourceParamMapper mapper) {
        super(mapper);
    }
}
