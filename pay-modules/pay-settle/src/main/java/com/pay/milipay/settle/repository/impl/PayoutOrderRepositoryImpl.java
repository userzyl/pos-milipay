package com.pay.milipay.settle.repository.impl;

import com.pay.milipay.settle.repository.PayoutOrderRepository;
import com.pay.milipay.settle.repository.model.PayoutOrderPO;
import com.pay.milipay.settle.mapper.PayoutOrderMapper;
import com.pay.milipay.settle.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class PayoutOrderRepositoryImpl extends AbstractRepository<PayoutOrderPO, PayoutOrderMapper> implements PayoutOrderRepository {

    public PayoutOrderRepositoryImpl(PayoutOrderMapper mapper) {
        super(mapper);
    }
}
