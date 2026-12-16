package com.pay.milipay.channel.repository.impl;

import com.pay.milipay.channel.repository.SourceSceneRepository;
import com.pay.milipay.channel.repository.model.SourceScenePO;
import com.pay.milipay.channel.mapper.SourceSceneMapper;
import com.pay.milipay.channel.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class SourceSceneRepositoryImpl extends AbstractRepository<SourceScenePO, SourceSceneMapper> implements SourceSceneRepository {

    public SourceSceneRepositoryImpl(SourceSceneMapper mapper) {
        super(mapper);
    }
}
