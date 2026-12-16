package com.pay.milipay.settle.repository.impl;

import com.pay.milipay.settle.repository.SettleOrderRepository;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.mapper.SettleOrderMapper;
import com.pay.milipay.settle.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SettleOrderRepositoryImpl extends AbstractRepository<SettleOrderPO, SettleOrderMapper> implements SettleOrderRepository {

    public SettleOrderRepositoryImpl(SettleOrderMapper mapper) {
        super(mapper);
    }
}
