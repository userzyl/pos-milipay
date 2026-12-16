package com.pay.milipay.trade.repository.impl;

import com.pay.milipay.trade.repository.PayOrderTraceRepository;
import com.pay.milipay.trade.repository.model.PayOrderTracePO;
import com.pay.milipay.trade.mapper.PayOrderTraceMapper;
import com.pay.milipay.trade.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class PayOrderTraceRepositoryImpl extends AbstractRepository<PayOrderTracePO, PayOrderTraceMapper> implements PayOrderTraceRepository {

    public PayOrderTraceRepositoryImpl(PayOrderTraceMapper mapper) {
        super(mapper);
    }
}
