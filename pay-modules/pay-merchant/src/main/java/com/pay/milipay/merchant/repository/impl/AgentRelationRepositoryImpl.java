package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.AgentRelationRepository;
import com.pay.milipay.merchant.repository.model.AgentRelationPO;
import com.pay.milipay.merchant.mapper.AgentRelationMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class AgentRelationRepositoryImpl extends AbstractRepository<AgentRelationPO, AgentRelationMapper> implements AgentRelationRepository {

    public AgentRelationRepositoryImpl(AgentRelationMapper mapper) {
        super(mapper);
    }
}
