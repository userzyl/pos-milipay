package com.pay.milipay.reverse.repository.impl;

import com.pay.milipay.reverse.repository.ChargebackCaseRepository;
import com.pay.milipay.reverse.repository.model.ChargebackCasePO;
import com.pay.milipay.reverse.mapper.ChargebackCaseMapper;
import com.pay.milipay.reverse.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.reverse", name = "enabled", havingValue = "true")
public class ChargebackCaseRepositoryImpl extends AbstractRepository<ChargebackCasePO, ChargebackCaseMapper> implements ChargebackCaseRepository {

    public ChargebackCaseRepositoryImpl(ChargebackCaseMapper mapper) {
        super(mapper);
    }
}
