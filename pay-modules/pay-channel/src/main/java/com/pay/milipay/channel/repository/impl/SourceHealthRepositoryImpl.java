package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.repository.SourceHealthRepository;
import com.pay.milipay.channel.repository.model.SourceHealthPO;
import com.pay.milipay.channel.mapper.SourceHealthMapper;
import com.pay.milipay.channel.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class SourceHealthRepositoryImpl extends AbstractRepository<SourceHealthPO, SourceHealthMapper> implements SourceHealthRepository {

    public SourceHealthRepositoryImpl(SourceHealthMapper mapper) {
        super(mapper);
    }
}
