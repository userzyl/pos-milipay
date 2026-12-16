package com.pay.milipay.risk.repository.impl;

import com.pay.milipay.risk.repository.LegalHoldRepository;
import com.pay.milipay.risk.repository.model.LegalHoldPO;
import com.pay.milipay.risk.mapper.LegalHoldMapper;
import com.pay.milipay.risk.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class LegalHoldRepositoryImpl extends AbstractRepository<LegalHoldPO, LegalHoldMapper> implements LegalHoldRepository {

    public LegalHoldRepositoryImpl(LegalHoldMapper mapper) {
        super(mapper);
    }
}
