package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.LimitPolicyRepository;
import com.pay.milipay.govern.repository.model.LimitPolicyPO;
import com.pay.milipay.govern.mapper.LimitPolicyMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class LimitPolicyRepositoryImpl extends AbstractRepository<LimitPolicyPO, LimitPolicyMapper> implements LimitPolicyRepository {

    public LimitPolicyRepositoryImpl(LimitPolicyMapper mapper) {
        super(mapper);
    }
}
