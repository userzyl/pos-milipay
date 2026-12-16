package com.pay.milipay.risk.repository.impl;

import com.pay.milipay.risk.repository.JudicialAssistRepository;
import com.pay.milipay.risk.repository.model.JudicialAssistPO;
import com.pay.milipay.risk.mapper.JudicialAssistMapper;
import com.pay.milipay.risk.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class JudicialAssistRepositoryImpl extends AbstractRepository<JudicialAssistPO, JudicialAssistMapper> implements JudicialAssistRepository {

    public JudicialAssistRepositoryImpl(JudicialAssistMapper mapper) {
        super(mapper);
    }
}
