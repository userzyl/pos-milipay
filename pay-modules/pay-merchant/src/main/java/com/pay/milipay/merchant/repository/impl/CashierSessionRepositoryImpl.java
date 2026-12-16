package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.CashierSessionRepository;
import com.pay.milipay.merchant.repository.model.CashierSessionPO;
import com.pay.milipay.merchant.mapper.CashierSessionMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class CashierSessionRepositoryImpl extends AbstractRepository<CashierSessionPO, CashierSessionMapper> implements CashierSessionRepository {

    public CashierSessionRepositoryImpl(CashierSessionMapper mapper) {
        super(mapper);
    }
}
